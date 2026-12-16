/*
 * This program is part of the OpenLMIS logistics management information system platform software.
 * Copyright © 2017 VillageReach
 *
 * This program is free software: you can redistribute it and/or modify it under the terms
 * of the GNU Affero General Public License as published by the Free Software Foundation, either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU Affero General Public License for more details. You should have received a copy of
 * the GNU Affero General Public License along with this program. If not, see
 * http://www.gnu.org/licenses.  For additional information contact info@OpenLMIS.org.
 */

package org.openlmis.fulfillment.service;

import static java.util.Collections.emptyList;
import static java.util.Collections.singleton;
import static org.apache.commons.collections.CollectionUtils.isEmpty;
import static org.openlmis.fulfillment.domain.OrderStatus.CREATING;
import static org.openlmis.fulfillment.domain.OrderStatus.FULFILLING;
import static org.openlmis.fulfillment.domain.OrderStatus.IN_ROUTE;
import static org.openlmis.fulfillment.domain.OrderStatus.ORDERED;
import static org.openlmis.fulfillment.domain.OrderStatus.READY_TO_PACK;
import static org.openlmis.fulfillment.domain.OrderStatus.SHIPPED;
import static org.openlmis.fulfillment.domain.OrderStatus.TRANSFER_FAILED;
import static org.openlmis.fulfillment.i18n.MessageKeys.ORDER_REQUISITION_LESS_ORDERABLE_NOT_FOUND;
import static org.openlmis.fulfillment.i18n.MessageKeys.ORDER_UPDATE_INVALID_STATUS;
import static org.openlmis.fulfillment.service.PermissionService.ORDERS_EDIT;
import static org.openlmis.fulfillment.service.PermissionService.ORDERS_VIEW;
import static org.openlmis.fulfillment.service.PermissionService.PODS_MANAGE;
import static org.openlmis.fulfillment.service.PermissionService.PODS_VIEW;
import static org.openlmis.fulfillment.service.PermissionService.SHIPMENTS_EDIT;
import static org.openlmis.fulfillment.service.PermissionService.SHIPMENTS_VIEW;
import static org.openlmis.fulfillment.service.PermissionService.TRANSFERS_RECEIVE;
import static org.openlmis.fulfillment.service.PermissionService.TRANSFERS_REQUEST;
import static org.openlmis.fulfillment.service.PermissionService.TRANSFERS_SEND;
import static org.openlmis.fulfillment.service.PermissionService.TRANSFERS_VIEW;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import org.javers.common.collections.Sets;
import org.openlmis.fulfillment.domain.FtpTransferProperties;
import org.openlmis.fulfillment.domain.Order;
import org.openlmis.fulfillment.domain.OrderLineItem;
import org.openlmis.fulfillment.domain.OrderNumberConfiguration;
import org.openlmis.fulfillment.domain.OrderStatsData;
import org.openlmis.fulfillment.domain.OrderStatus;
import org.openlmis.fulfillment.domain.OrderType;
import org.openlmis.fulfillment.domain.TransferProperties;
import org.openlmis.fulfillment.domain.TransferType;
import org.openlmis.fulfillment.domain.UpdateDetails;
import org.openlmis.fulfillment.domain.VersionEntityReference;
import org.openlmis.fulfillment.extension.ExtensionManager;
import org.openlmis.fulfillment.extension.point.ExtensionPointId;
import org.openlmis.fulfillment.extension.point.OrderCreatePostProcessor;
import org.openlmis.fulfillment.extension.point.OrderNumberGenerator;
import org.openlmis.fulfillment.repository.OrderNumberConfigurationRepository;
import org.openlmis.fulfillment.repository.OrderRepository;
import org.openlmis.fulfillment.repository.TransferPropertiesRepository;
import org.openlmis.fulfillment.repository.custom.PermittedFacilities;
import org.openlmis.fulfillment.service.referencedata.FacilityReferenceDataService;
import org.openlmis.fulfillment.service.referencedata.OrderableDto;
import org.openlmis.fulfillment.service.referencedata.OrderableReferenceDataService;
import org.openlmis.fulfillment.service.referencedata.PeriodReferenceDataService;
import org.openlmis.fulfillment.service.referencedata.PermissionStrings;
import org.openlmis.fulfillment.service.referencedata.ProcessingPeriodDto;
import org.openlmis.fulfillment.service.referencedata.ProgramDto;
import org.openlmis.fulfillment.service.referencedata.ProgramReferenceDataService;
import org.openlmis.fulfillment.service.referencedata.UserDto;
import org.openlmis.fulfillment.util.AuthenticationHelper;
import org.openlmis.fulfillment.util.DateHelper;
import org.openlmis.fulfillment.web.NumberOfOrdersData;
import org.openlmis.fulfillment.web.OrderNotFoundException;
import org.openlmis.fulfillment.web.ValidationException;
import org.openlmis.fulfillment.web.util.OrderDto;
import org.openlmis.fulfillment.web.util.VersionIdentityDto;
import org.slf4j.ext.XLogger;
import org.slf4j.ext.XLoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
public class OrderService {

  private static final XLogger XLOGGER = XLoggerFactory.getXLogger(OrderService.class);

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private TransferPropertiesRepository transferPropertiesRepository;

  @Autowired
  private PeriodReferenceDataService periodService;

  @Autowired
  private ProgramReferenceDataService programReferenceDataService;

  @Autowired
  private FacilityReferenceDataService facilityReferenceDataService;

  @Autowired
  private OrderableReferenceDataService orderableReferenceDataService;

  @Autowired
  private OrderNumberConfigurationRepository orderNumberConfigurationRepository;

  @Autowired
  private ExtensionManager extensionManager;

  @Autowired
  private DateHelper dateHelper;

  @Autowired
  private PermissionService permissionService;

  @Autowired
  private AuthenticationHelper authenticationHelper;

  @PersistenceContext
  private EntityManager entityManager;

  /**
   * Creates an order.
   *
   * @param orderDto object that order will be created from.
   * @return created Order.
   */
  public Order createOrder(OrderDto orderDto, UUID userId) {
    Order order = Order.newInstance(orderDto,
        new UpdateDetails(userId, dateHelper.getCurrentDateTimeWithSystemZone()));

    setOrderCode(order);
    Order newOrder = save(order);

    OrderCreatePostProcessor orderCreatePostProcessor = extensionManager.getExtension(
        ExtensionPointId.ORDER_CREATE_POST_POINT_ID, OrderCreatePostProcessor.class);
    orderCreatePostProcessor.process(order);

    XLOGGER.debug("Created new order with id: {}", order.getId());
    return newOrder;
  }

  /**
   * Creates requisition-less order. The ordered quantities are stored as received, i.e. in
   * dispensing units (doses); they are converted to packs by
   * {@link #convertOrderedQuantitiesToPacks(Order)} at send time. Until then a requisition-less
   * order's line item quantities are NOT in the packs unit that the rest of fulfillment assumes.
   *
   * @param orderDto object that order will be created from.
   * @return created Order.
   */
  public Order createRequisitionLessOrder(OrderDto orderDto, UUID userId) {
    return createManualOrder(orderDto, userId, OrderType.REQUISITION_LESS);
  }

  /**
   * Creates a transfer request: an order in which the requesting facility asks a transfer partner
   * for stock. It is stored like a requisition-less order (ordered quantities in doses until sent),
   * but with the {@link OrderType#TRANSFER_REQUEST} type.
   *
   * @param orderDto object that order will be created from.
   * @return created Order.
   */
  public Order createTransferRequest(OrderDto orderDto, UUID userId) {
    return createManualOrder(orderDto, userId, OrderType.TRANSFER_REQUEST);
  }

  /**
   * Creates a transfer push: an order in which the supplying facility sends stock to a transfer
   * partner without a prior request. The order is saved ORDERED, ready to be shipped right away;
   * unlike the other manual orders its ordered quantities are already in packs.
   *
   * @param order new order to save, with its facilities, program, creator and line items set.
   * @return saved Order.
   */
  public Order createTransferPush(Order order) {
    return saveManualOrder(order, OrderType.TRANSFER_PUSH, ORDERED);
  }

  private Order createManualOrder(OrderDto orderDto, UUID userId, OrderType type) {
    Order order = Order.newInstance(orderDto,
        new UpdateDetails(userId, dateHelper.getCurrentDateTimeWithSystemZone()));

    return saveManualOrder(order, type, CREATING);
  }

  private Order saveManualOrder(Order order, OrderType type, OrderStatus status) {
    setOrderCode(order);
    order.setStatus(status);
    order.setType(type);

    entityManager.persist(order);

    XLOGGER.debug("Created {} order with id: {}", type, order.getId());
    return order;
  }

  /**
   * Updates requisition-less order.
   *
   * @param orderId UUID of order which we want to update.
   * @param orderDto object that will be used to update order.
   * @return updated Order.
   */
  public Order updateOrder(UUID orderId, OrderDto orderDto, UUID userId) {
    Order order = Order.newInstance(orderDto,
        new UpdateDetails(userId, dateHelper.getCurrentDateTimeWithSystemZone()));

    Order toUpdate = orderRepository.findById(orderId)
        .orElseThrow(() -> new OrderNotFoundException(orderId));

    if (CREATING != toUpdate.getStatus()) {
      throw new ValidationException(ORDER_UPDATE_INVALID_STATUS, CREATING.toString());
    }

    toUpdate.updateFrom(order);

    orderRepository.save(toUpdate);

    XLOGGER.debug("Updated requisition-less order with id: {}", toUpdate.getId());
    return toUpdate;
  }

  /**
   * Converts the ordered quantities of a requisition-less order from dispensing units (doses) to
   * packs, applying each orderable's pack rounding configuration - so the stored quantity matches
   * the packs contract used by requisition-based orders and by all fulfillment consumers. No-op for
   * requisition-based orders (externalId set), which already carry packs.
   *
   * @param order the order whose line item quantities should be converted in place
   */
  public void convertOrderedQuantitiesToPacks(Order order) {
    if (order.getExternalId() != null) {
      // defense-in-depth: only requisition-less orders store ordered quantity in doses;
      // packsToOrder is not idempotent, so it must never run on a requisition-based (packs) order
      return;
    }

    List<OrderLineItem> lineItems = order.getOrderLineItems();
    if (isEmpty(lineItems)) {
      return;
    }

    Set<VersionEntityReference> identities = lineItems.stream()
        .map(OrderLineItem::getOrderable)
        .collect(Collectors.toSet());

    Map<VersionIdentityDto, OrderableDto> orderables = orderableReferenceDataService
        .findByIdentities(identities)
        .stream()
        .collect(Collectors.toMap(OrderableDto::getIdentity, orderable -> orderable));

    for (OrderLineItem lineItem : lineItems) {
      if (null == lineItem.getOrderedQuantity()) {
        // OrderValidator rejects null quantities before send; skip defensively so a caller that
        // bypasses validation does not hit an NPE when unboxing into packsToOrder(long)
        continue;
      }

      OrderableDto orderable = orderables.get(new VersionIdentityDto(lineItem.getOrderable()));
      if (null == orderable) {
        throw new ValidationException(ORDER_REQUISITION_LESS_ORDERABLE_NOT_FOUND,
            lineItem.getOrderable().getId().toString());
      }
      lineItem.setOrderedQuantity(orderable.packsToOrder(lineItem.getOrderedQuantity()));
    }
  }

  /**
   * Finds orders matching all of provided parameters.
   *
   * @param params provided parameters.
   * @return ist of Orders with matched parameters.
   */
  public Page<Order> searchOrders(OrderSearchParams params, Pageable pageable) {
    XLOGGER.debug("order service search startDate {}", params.getPeriodStartDate());
    XLOGGER.debug("order service search endDate {}", params.getPeriodEndDate());

    UserDto user = authenticationHelper.getCurrentUser();

    Set<UUID> processingPeriodIds = null;

    if (null != params.getPeriodStartDate() || null != params.getPeriodEndDate()) {
      processingPeriodIds = periodService
          .search(params.getPeriodStartDate(), params.getPeriodEndDate())
          .stream()
          .map(ProcessingPeriodDto::getId)
          .collect(Collectors.toSet());
      if (isEmpty(processingPeriodIds)) {
        return new PageImpl<>(emptyList(), pageable, 0);
      }
    }

    if (null != params.getProcessingPeriodId()) {
      if (null == processingPeriodIds
          || processingPeriodIds.contains(params.getProcessingPeriodId())) {
        processingPeriodIds = singleton(params.getProcessingPeriodId());
        XLOGGER.debug("order service search period ids {}", processingPeriodIds);
      } else {
        return new PageImpl<>(emptyList(), pageable, 0);
      }
    }

    if (null != user) {
      PermissionStrings.Handler handler = permissionService.getPermissionStrings(user.getId());

      return orderRepository.searchOrders(
          params, processingPeriodIds, pageable, getPermittedFacilities(handler));

    } else {
      return orderRepository.searchOrders(params, processingPeriodIds, pageable);
    }
  }

  /**
   * Finds information about the number of orders to be executed and received.
   *
   * @return Map containing orders data.
   */
  public NumberOfOrdersData getOrdersData() {
    UserDto user = authenticationHelper.getCurrentUser();
    PermissionStrings.Handler handler = permissionService.getPermissionStrings(user.getId());

    PermittedFacilities permittedFacilities = getPermittedFacilities(handler);
    NumberOfOrdersData ordersData = new NumberOfOrdersData();
    OrderSearchParams params = new OrderSearchParams();

    params.setStatus(Sets.asSet(FULFILLING.name(), ORDERED.name()));
    ordersData.setOrdersToBeExecuted(orderRepository.countOrders(params, null,
        permittedFacilities));

    params.setStatus(Sets.asSet(READY_TO_PACK.name(), SHIPPED.name(), IN_ROUTE.name()));
    ordersData.setOrdersToBeReceived(orderRepository.countOrders(params, null,
        permittedFacilities));

    return ordersData;
  }

  private PermittedFacilities getPermittedFacilities(PermissionStrings.Handler handler) {
    return new PermittedFacilities(
        handler.getFacilityIds(ORDERS_EDIT, ORDERS_VIEW, SHIPMENTS_EDIT, SHIPMENTS_VIEW),
        handler.getFacilityIds(PODS_MANAGE, PODS_VIEW),
        handler.getFacilityIds(TRANSFERS_VIEW, TRANSFERS_SEND),
        handler.getFacilityIds(TRANSFERS_VIEW, TRANSFERS_REQUEST, TRANSFERS_RECEIVE));
  }

  /**
   * Saves a new instance of order. The method also stores the order in local directory and try to
   * send (if there are FTP transfer properties) to an FTP server. Also, the status field in the
   * order will be updated.
   *
   * @param order instance
   * @return passed instance after save.
   */
  public Order save(Order order) {
    setOrderStatus(order);

    // save order
    if (order.getId() == null) {
      entityManager.persist(order);
    }

    entityManager.flush();
    entityManager.clear();

    return order;
  }


  /**
   * Returns statistics data regarding number of orders with each status available
   * in the system.
   *
   * @param facilityId Facility ID.
   * @return OrderStatsData object.
   */
  public OrderStatsData getStatusesStatsData(UUID facilityId) {
    Map<String, Long> statusesStats = new HashMap<>();
    for (OrderStatus status : OrderStatus.values()) {
      statusesStats.put(
          status.name(),
          orderRepository.countByFacilityIdAndStatus(facilityId, status)
      );
    }
    OrderStatsData orderStatsData = new OrderStatsData();
    orderStatsData.setFacilityId(facilityId);
    orderStatsData.setStatusesStats(statusesStats);

    return orderStatsData;
  }

  private void setOrderCode(Order order) {
    ProgramDto program = programReferenceDataService.findOne(order.getProgramId());

    OrderNumberConfiguration orderNumberConfiguration =
        orderNumberConfigurationRepository.findAll().iterator().next();

    OrderNumberGenerator orderNumberGenerator =
        extensionManager.getExtension(ExtensionPointId.ORDER_NUMBER_POINT_ID,
            OrderNumberGenerator.class);

    String orderNumber = orderNumberGenerator.generate(order);

    order.setOrderCode(orderNumberConfiguration.formatOrderNumber(order, program, orderNumber));
  }

  private void setOrderStatus(Order order) {
    // Is the order associated with a supply line?
    if (null != order.getSupplyingFacilityId()) {
      // Is the supplying facility have the FTP configuration?

      ProgramDto program = programReferenceDataService.findOne(order.getProgramId());
      Optional<ProgramDto> supportedProgram = facilityReferenceDataService
          .findOne(order.getSupplyingFacilityId())
          .getSupportedPrograms()
          .stream()
          .filter(p -> program.getCode().equals(p.getCode()))
          .findFirst();

      if (supportedProgram.isPresent() && supportedProgram.get().isSupportLocallyFulfilled()) {
        order.prepareToLocalFulfill();
      } else {
        TransferProperties properties = transferPropertiesRepository
            .findFirstByFacilityIdAndTransferType(order.getSupplyingFacilityId(),
                TransferType.ORDER);

        if (null == properties) {
          // Set order status as TRANSFER_FAILED
          order.setStatus(TRANSFER_FAILED);
        } else {
          // Is the export-orders flag enabled on the supply line associated with the order
          // yes -> Set order status as IN_ROUTE
          // no  -> Set order status as READY_TO_PACK
          order.setStatus(properties instanceof FtpTransferProperties ? IN_ROUTE : READY_TO_PACK);
        }
      }
    } else {
      // Set order status as TRANSFER_FAILED
      order.setStatus(TRANSFER_FAILED);
    }
  }
}
