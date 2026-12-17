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

import static org.hamcrest.Matchers.arrayContaining;
import static org.hamcrest.Matchers.hasProperty;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyZeroInteractions;
import static org.mockito.Mockito.when;
import static org.openlmis.fulfillment.i18n.MessageKeys.ORDER_NOT_FOUND;
import static org.openlmis.fulfillment.i18n.MessageKeys.PERMISSIONS_MISSING;
import static org.openlmis.fulfillment.i18n.MessageKeys.PERMISSION_MISSING;
import static org.openlmis.fulfillment.service.PermissionService.ORDERS_DELETE;
import static org.openlmis.fulfillment.service.PermissionService.ORDERS_EDIT;
import static org.openlmis.fulfillment.service.PermissionService.ORDERS_TRANSFER;
import static org.openlmis.fulfillment.service.PermissionService.ORDERS_VIEW;
import static org.openlmis.fulfillment.service.PermissionService.ORDER_CREATE;
import static org.openlmis.fulfillment.service.PermissionService.PODS_MANAGE;
import static org.openlmis.fulfillment.service.PermissionService.PODS_VIEW;
import static org.openlmis.fulfillment.service.PermissionService.SHIPMENTS_EDIT;
import static org.openlmis.fulfillment.service.PermissionService.SHIPMENTS_VIEW;
import static org.openlmis.fulfillment.service.PermissionService.SYSTEM_SETTINGS_MANAGE;
import static org.openlmis.fulfillment.service.PermissionService.TRANSFERS_RECEIVE;
import static org.openlmis.fulfillment.service.PermissionService.TRANSFERS_REQUEST;
import static org.openlmis.fulfillment.service.PermissionService.TRANSFERS_SEND;
import static org.openlmis.fulfillment.service.PermissionService.TRANSFERS_VIEW;
import static org.openlmis.fulfillment.testutils.OAuth2AuthenticationDataBuilder.API_KEY_PREFIX;
import static org.openlmis.fulfillment.testutils.OAuth2AuthenticationDataBuilder.SERVICE_CLIENT_ID;

import com.google.common.collect.ImmutableMap;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.ExpectedException;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.runners.MockitoJUnitRunner;
import org.openlmis.fulfillment.OrderDataBuilder;
import org.openlmis.fulfillment.ProofOfDeliveryDataBuilder;
import org.openlmis.fulfillment.domain.Order;
import org.openlmis.fulfillment.domain.OrderType;
import org.openlmis.fulfillment.domain.ProofOfDelivery;
import org.openlmis.fulfillment.domain.Shipment;
import org.openlmis.fulfillment.domain.ShipmentDraft;
import org.openlmis.fulfillment.repository.OrderRepository;
import org.openlmis.fulfillment.service.referencedata.RightDto;
import org.openlmis.fulfillment.service.referencedata.UserDto;
import org.openlmis.fulfillment.service.referencedata.UserReferenceDataService;
import org.openlmis.fulfillment.service.transfer.TransferDirection;
import org.openlmis.fulfillment.testutils.DtoGenerator;
import org.openlmis.fulfillment.testutils.OAuth2AuthenticationDataBuilder;
import org.openlmis.fulfillment.testutils.ShipmentDataBuilder;
import org.openlmis.fulfillment.testutils.ShipmentDraftDataBuilder;
import org.openlmis.fulfillment.util.AuthenticationHelper;
import org.openlmis.fulfillment.web.MissingPermissionException;
import org.openlmis.fulfillment.web.ValidationException;
import org.openlmis.fulfillment.web.shipment.ShipmentDto;
import org.openlmis.fulfillment.web.shipment.ShipmentDtoDataBuilder;
import org.openlmis.fulfillment.web.util.OrderObjectReferenceDto;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.provider.OAuth2Authentication;
import org.springframework.test.util.ReflectionTestUtils;

@SuppressWarnings("PMD.TooManyMethods")
@RunWith(MockitoJUnitRunner.class)
public class PermissionServiceTest {

  @Rule
  public final ExpectedException exception = ExpectedException.none();

  @Mock
  private UserReferenceDataService userReferenceDataService;

  @Mock
  private AuthenticationHelper authenticationHelper;

  @Mock
  private OrderRepository orderRepository;

  @InjectMocks
  private PermissionService permissionService;

  @Mock
  private SecurityContext securityContext;

  private UserDto user = DtoGenerator.of(UserDto.class);
  private List<RightDto> rights = DtoGenerator.of(RightDto.class, 14);
  private Map<String, RightDto> rightsMap = ImmutableMap
      .<String, RightDto>builder()
      .put(ORDERS_TRANSFER, rights.get(0))
      .put(PODS_MANAGE, rights.get(1))
      .put(PODS_VIEW, rights.get(2))
      .put(ORDERS_VIEW, rights.get(3))
      .put(ORDERS_EDIT, rights.get(4))
      .put(SHIPMENTS_VIEW, rights.get(5))
      .put(SHIPMENTS_EDIT, rights.get(6))
      .put(SYSTEM_SETTINGS_MANAGE, rights.get(7))
      .put(ORDER_CREATE, rights.get(8))
      .put(ORDERS_DELETE, rights.get(9))
      .put(TRANSFERS_VIEW, rights.get(10))
      .put(TRANSFERS_REQUEST, rights.get(11))
      .put(TRANSFERS_SEND, rights.get(12))
      .put(TRANSFERS_RECEIVE, rights.get(13))
      .build();

  private ProofOfDelivery pod = new ProofOfDeliveryDataBuilder().build();
  private Shipment shipment = pod.getShipment();
  private Order order = shipment.getOrder();

  private ShipmentDto shipmentDto = new ShipmentDtoDataBuilder()
      .withOrder(new OrderObjectReferenceDto(order.getId()))
      .build();

  private Order transfer = new OrderDataBuilder().withType(OrderType.TRANSFER_REQUEST).build();
  private Shipment transferShipment = new ShipmentDataBuilder().withOrder(transfer).build();
  private ProofOfDelivery transferPod = new ProofOfDeliveryDataBuilder()
      .withShipment(transferShipment)
      .build();
  private ShipmentDraft transferDraft = new ShipmentDraftDataBuilder().withOrder(transfer).build();
  private ShipmentDto transferShipmentDto = new ShipmentDtoDataBuilder()
      .withOrder(new OrderObjectReferenceDto(transfer.getId()))
      .build();

  private OAuth2Authentication trustedClient = new OAuth2AuthenticationDataBuilder()
      .buildServiceAuthentication();
  private OAuth2Authentication userClient = new OAuth2AuthenticationDataBuilder()
      .buildUserAuthentication();
  private OAuth2Authentication apiKeyClient = new OAuth2AuthenticationDataBuilder()
      .buildApiKeyAuthentication();

  @Before
  public void setUp() {
    SecurityContextHolder.setContext(securityContext);

    user.setId(order.getCreatedById());

    when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));
    when(orderRepository.findById(transfer.getId())).thenReturn(Optional.of(transfer));

    rightsMap.forEach((right, details) ->
        when(authenticationHelper.getRight(right)).thenReturn(details));

    when(authenticationHelper.getCurrentUser()).thenReturn(user);
    when(securityContext.getAuthentication()).thenReturn(userClient);

    ReflectionTestUtils.setField(permissionService, "serviceTokenClientId", SERVICE_CLIENT_ID);
    ReflectionTestUtils.setField(permissionService, "apiKeyPrefix", API_KEY_PREFIX);
  }

  @Test
  public void canTransferOrder() {
    mockHasRight(ORDERS_TRANSFER, null, null, order.getSupplyingFacilityId());

    permissionService.canTransferOrder(order);

    verifyRight(ORDERS_TRANSFER, null, null, order.getSupplyingFacilityId());
  }

  @Test
  public void cannotTransferOrder() {
    expectException(ORDERS_TRANSFER);

    permissionService.canTransferOrder(order);
  }

  @Test
  public void canCancelOrder() {
    mockHasRight(ORDERS_EDIT, null, null, order.getSupplyingFacilityId());

    permissionService.canCancelOrder(order);

    verifyRight(ORDERS_EDIT, null, null, order.getSupplyingFacilityId());
  }

  @Test
  public void cannotCancelOrder() {
    expectException(ORDERS_EDIT);

    permissionService.canCancelOrder(order);
  }

  @Test
  public void canManageSystemSettingsByServiceToken() {
    when(securityContext.getAuthentication()).thenReturn(trustedClient);

    permissionService.canManageSystemSettings();

    verifyZeroInteractions(authenticationHelper, userReferenceDataService);
  }

  @Test
  public void cannotManageSystemSettingsByApiKeyToken() {
    when(securityContext.getAuthentication()).thenReturn(apiKeyClient);
    expectException(SYSTEM_SETTINGS_MANAGE);

    //If endpoint does not allow for service level token authorization, method will throw Exception.
    permissionService.canManageSystemSettings();
  }

  @Test
  public void canManageSystemSettingsByUserToken() {
    mockHasRight(SYSTEM_SETTINGS_MANAGE, null, null, null);

    permissionService.canManageSystemSettings();

    verifyRight(SYSTEM_SETTINGS_MANAGE, null, null, null);
  }

  @Test
  public void cannotManageSystemSettingsByUserToken() {
    expectException(SYSTEM_SETTINGS_MANAGE);

    permissionService.canManageSystemSettings();
  }

  @Test
  public void canManagePod() {
    mockHasRight(PODS_MANAGE, pod.getReceivingFacilityId(), pod.getProgramId(), null);

    permissionService.canManagePod(pod);

    verifyRight(PODS_MANAGE, pod.getReceivingFacilityId(), pod.getProgramId(), null);
  }

  @Test
  public void cannotManagePod() {
    expectException(PODS_MANAGE);

    permissionService.canManagePod(pod);
  }

  @Test
  public void canViewPod() {
    mockHasRight(PODS_VIEW, pod.getReceivingFacilityId(), pod.getProgramId(), null);

    permissionService.canViewPod(pod);

    verifyRight(PODS_VIEW, pod.getReceivingFacilityId(), pod.getProgramId(), null);
  }

  @Test
  public void canViewPodWithPodManageRight() {
    mockHasRight(PODS_MANAGE, pod.getReceivingFacilityId(), pod.getProgramId(), null);

    permissionService.canViewPod(pod);

    verifyRight(PODS_MANAGE, pod.getReceivingFacilityId(), pod.getProgramId(), null);
  }

  @Test
  public void canViewPodWithShipmentEditRight() {
    mockHasRight(SHIPMENTS_EDIT, null, null, pod.getSupplyingFacilityId());

    permissionService.canViewPod(pod);

    verifyRight(SHIPMENTS_EDIT, null, null, pod.getSupplyingFacilityId());
  }

  @Test
  public void cannotViewPod() {
    expectException(PODS_MANAGE, PODS_VIEW, SHIPMENTS_EDIT);

    permissionService.canViewPod(pod);
  }

  @Test
  public void canViewOrder() {
    mockHasRight(ORDERS_VIEW, null, null, order.getSupplyingFacilityId());

    permissionService.canViewOrder(order);

    verifyRight(ORDERS_VIEW, null, null, order.getSupplyingFacilityId());
  }

  @Test
  public void canViewOrderWithOrderEditRight() {
    mockHasRight(ORDERS_EDIT, null, null, order.getSupplyingFacilityId());

    permissionService.canViewOrder(order);

    verifyRight(ORDERS_EDIT, null, null, order.getSupplyingFacilityId());
  }

  @Test
  public void canViewOrderWithShipmentEditRight() {
    mockHasRight(SHIPMENTS_EDIT, null, null, order.getSupplyingFacilityId());

    permissionService.canViewOrder(order);

    verifyRight(SHIPMENTS_EDIT, null, null, order.getSupplyingFacilityId());
  }

  @Test
  public void canViewOrderWithShipmentViewRight() {
    mockHasRight(SHIPMENTS_VIEW, null, null, order.getSupplyingFacilityId());

    permissionService.canViewOrder(order);

    verifyRight(SHIPMENTS_VIEW, null, null, order.getSupplyingFacilityId());
  }

  @Test
  public void canViewOrderWithPodViewRight() {
    mockHasRight(PODS_VIEW, order.getRequestingFacilityId(), order.getProgramId(), null);

    permissionService.canViewOrder(order);

    verifyRight(PODS_VIEW, order.getRequestingFacilityId(), order.getProgramId(), null);
  }

  @Test
  public void canViewOrderWithPodManageRight() {
    mockHasRight(PODS_MANAGE, order.getRequestingFacilityId(), order.getProgramId(), null);

    permissionService.canViewOrder(order);

    verifyRight(PODS_MANAGE, order.getRequestingFacilityId(), order.getProgramId(), null);
  }

  @Test
  public void cannotViewOrder() {
    expectException(
        ORDERS_VIEW, ORDERS_EDIT, SHIPMENTS_EDIT, SHIPMENTS_VIEW, PODS_VIEW, PODS_MANAGE
    );

    permissionService.canViewOrder(order);
  }

  @Test
  public void canEditOrder() {
    mockHasRight(ORDERS_EDIT, null, null, order.getSupplyingFacilityId());

    permissionService.canEditOrder(order);

    verifyRight(ORDERS_EDIT, null, null, order.getSupplyingFacilityId());
  }

  @Test
  public void cannotEditOrder() {
    expectException(ORDERS_EDIT);

    permissionService.canEditOrder(order);
  }

  @Test
  public void canCreateOrder() {
    mockHasRight(ORDER_CREATE, null, null, order.getReceivingFacilityId());

    permissionService.canCreateOrder(order);

    verifyRight(ORDER_CREATE, null, null, order.getReceivingFacilityId());
  }

  @Test
  public void cannotCreateOrder() {
    expectException(ORDER_CREATE);

    permissionService.canCreateOrder(order);
  }

  @Test
  public void canRequestTransfer() {
    UUID requestingFacilityId = transfer.getRequestingFacilityId();
    mockHasRight(TRANSFERS_REQUEST, null, null, requestingFacilityId);

    permissionService.canRequestTransfer(requestingFacilityId);

    verifyRight(TRANSFERS_REQUEST, null, null, requestingFacilityId);
  }

  @Test
  public void cannotRequestTransferWithOrderCreate() {
    mockHasRight(ORDER_CREATE, null, null, transfer.getRequestingFacilityId());
    expectException(TRANSFERS_REQUEST);

    permissionService.canRequestTransfer(transfer.getRequestingFacilityId());
  }

  @Test
  public void canSendTransferWithTransfersSend() {
    UUID supplyingFacilityId = transfer.getSupplyingFacilityId();
    mockHasRight(TRANSFERS_SEND, null, null, supplyingFacilityId);

    permissionService.canSendTransfer(supplyingFacilityId);

    verifyRight(TRANSFERS_SEND, null, null, supplyingFacilityId);
  }

  @Test
  public void cannotSendTransferWithShipmentsEdit() {
    mockHasRight(SHIPMENTS_EDIT, null, null, transfer.getSupplyingFacilityId());
    expectException(TRANSFERS_SEND);

    permissionService.canSendTransfer(transfer.getSupplyingFacilityId());
  }

  @Test
  public void cannotSendTransfer() {
    expectException(TRANSFERS_SEND);

    permissionService.canSendTransfer(transfer.getSupplyingFacilityId());
  }

  @Test
  public void canViewRequestTransferPartnersWithTransfersRequest() {
    UUID facilityId = transfer.getRequestingFacilityId();
    mockHasRight(TRANSFERS_REQUEST, null, null, facilityId);

    permissionService.canViewTransferPartners(facilityId, TransferDirection.REQUEST);

    verifyRight(TRANSFERS_REQUEST, null, null, facilityId);
  }

  @Test
  public void cannotViewRequestTransferPartnersWithOrderCreate() {
    mockHasRight(ORDER_CREATE, null, null, transfer.getRequestingFacilityId());
    expectException(TRANSFERS_REQUEST);

    permissionService.canViewTransferPartners(transfer.getRequestingFacilityId(),
        TransferDirection.REQUEST);
  }

  @Test
  public void canViewSendTransferPartnersWithTransfersSend() {
    UUID facilityId = transfer.getSupplyingFacilityId();
    mockHasRight(TRANSFERS_SEND, null, null, facilityId);

    permissionService.canViewTransferPartners(facilityId, TransferDirection.SEND);

    verifyRight(TRANSFERS_SEND, null, null, facilityId);
  }

  @Test
  public void cannotViewSendTransferPartnersWithShipmentsEdit() {
    mockHasRight(SHIPMENTS_EDIT, null, null, transfer.getSupplyingFacilityId());
    expectException(TRANSFERS_SEND);

    permissionService.canViewTransferPartners(transfer.getSupplyingFacilityId(),
        TransferDirection.SEND);
  }

  @Test
  public void canDeleteOrder() {
    UUID receivingFacilityId = order.getReceivingFacilityId();
    mockHasRight(ORDERS_DELETE, null, null, receivingFacilityId);

    permissionService.canDeleteOrders(Collections.singletonList(order));

    verifyRight(ORDERS_DELETE, null, null, receivingFacilityId);
  }

  @Test
  public void cannotDeleteOrder() {
    expectException(ORDER_CREATE, ORDERS_DELETE);

    permissionService.canDeleteOrders(Collections.singletonList(order));
  }

  @Test
  public void canDeleteTransferRequestWithTransfersRequest() {
    mockHasRight(TRANSFERS_REQUEST, null, null, transfer.getRequestingFacilityId());

    permissionService.canDeleteOrders(Collections.singletonList(transfer));

    verifyRight(TRANSFERS_REQUEST, null, null, transfer.getRequestingFacilityId());
  }

  @Test
  public void cannotDeleteTransferRequestWithOrderCreate() {
    mockHasRight(ORDER_CREATE, null, null, transfer.getReceivingFacilityId());
    expectException(TRANSFERS_REQUEST);

    permissionService.canDeleteOrders(Collections.singletonList(transfer));
  }

  @Test
  public void shouldCheckDeleteOnceForOrdersAtTheSameFacility() {
    UUID receivingFacilityId = order.getReceivingFacilityId();
    Order other = new OrderDataBuilder().withReceivingFacilityId(receivingFacilityId).build();
    mockHasRight(ORDERS_DELETE, null, null, receivingFacilityId);

    permissionService.canDeleteOrders(Arrays.asList(order, other));

    verifyRight(ORDERS_DELETE, null, null, receivingFacilityId);
  }

  @Test
  public void shouldCheckDeleteOnceForTransfersAtTheSameFacility() {
    UUID requestingFacilityId = transfer.getRequestingFacilityId();
    Order other = new OrderDataBuilder()
        .withType(OrderType.TRANSFER_REQUEST)
        .withRequestingFacilityId(requestingFacilityId)
        .build();
    mockHasRight(TRANSFERS_REQUEST, null, null, requestingFacilityId);

    permissionService.canDeleteOrders(Arrays.asList(transfer, other));

    verifyRight(TRANSFERS_REQUEST, null, null, requestingFacilityId);
  }

  @Test
  public void cannotDeleteOrdersWhenAnyFacilityIsNotPermitted() {
    Order other = new OrderDataBuilder().build();
    mockHasRight(ORDERS_DELETE, null, null, order.getReceivingFacilityId());
    expectException(ORDER_CREATE, ORDERS_DELETE);

    permissionService.canDeleteOrders(Arrays.asList(order, other));
  }

  @Test
  public void cannotDeleteOrdersWhenAnyOrderIsNotPermitted() {
    mockHasRight(ORDERS_DELETE, null, null, order.getReceivingFacilityId());
    expectException(TRANSFERS_REQUEST);

    permissionService.canDeleteOrders(Arrays.asList(order, transfer));
  }

  @Test
  public void canViewTransferWithTransfersViewAtSupplyingFacility() {
    mockHasRight(TRANSFERS_VIEW, null, null, transfer.getSupplyingFacilityId());

    permissionService.canViewOrder(transfer);
  }

  @Test
  public void canViewTransferWithTransfersViewAtRequestingFacility() {
    mockHasRight(TRANSFERS_VIEW, null, null, transfer.getRequestingFacilityId());

    permissionService.canViewOrder(transfer);
  }

  @Test
  public void canViewTransferWithTransfersSendAtSupplyingFacility() {
    mockHasRight(TRANSFERS_SEND, null, null, transfer.getSupplyingFacilityId());

    permissionService.canViewOrder(transfer);
  }

  @Test
  public void canViewTransferWithTransfersRequestAtRequestingFacility() {
    mockHasRight(TRANSFERS_REQUEST, null, null, transfer.getRequestingFacilityId());

    permissionService.canViewOrder(transfer);
  }

  @Test
  public void canViewTransferWithTransfersReceiveAtRequestingFacility() {
    mockHasRight(TRANSFERS_RECEIVE, null, null, transfer.getRequestingFacilityId());

    permissionService.canViewOrder(transfer);
  }

  @Test
  public void cannotViewTransferWithTransfersSendAtRequestingFacility() {
    mockHasRight(TRANSFERS_SEND, null, null, transfer.getRequestingFacilityId());
    expectTransferViewException();

    permissionService.canViewOrder(transfer);
  }

  @Test
  public void cannotViewTransferWithOrderRights() {
    mockHasRight(ORDERS_VIEW, null, null, transfer.getSupplyingFacilityId());
    mockHasRight(SHIPMENTS_EDIT, null, null, transfer.getSupplyingFacilityId());
    mockHasRight(PODS_MANAGE, transfer.getRequestingFacilityId(), transfer.getProgramId(), null);
    expectTransferViewException();

    permissionService.canViewOrder(transfer);
  }

  @Test
  public void cannotViewOrderWithTransfersView() {
    mockHasRight(TRANSFERS_VIEW, null, null, order.getSupplyingFacilityId());
    mockHasRight(TRANSFERS_VIEW, null, null, order.getRequestingFacilityId());
    expectException(
        ORDERS_VIEW, ORDERS_EDIT, SHIPMENTS_EDIT, SHIPMENTS_VIEW, PODS_VIEW, PODS_MANAGE
    );

    permissionService.canViewOrder(order);
  }

  @Test
  public void canCancelTransferWithTransfersSend() {
    mockHasRight(TRANSFERS_SEND, null, null, transfer.getSupplyingFacilityId());

    permissionService.canCancelOrder(transfer);

    verifyRight(TRANSFERS_SEND, null, null, transfer.getSupplyingFacilityId());
  }

  @Test
  public void cannotCancelTransferWithOrdersEdit() {
    mockHasRight(ORDERS_EDIT, null, null, transfer.getSupplyingFacilityId());
    expectException(TRANSFERS_SEND);

    permissionService.canCancelOrder(transfer);
  }

  @Test
  public void canManageTransferPodWithTransfersReceive() {
    mockHasRight(TRANSFERS_RECEIVE, null, null, transferPod.getReceivingFacilityId());

    permissionService.canManagePod(transferPod);

    verifyRight(TRANSFERS_RECEIVE, null, null, transferPod.getReceivingFacilityId());
  }

  @Test
  public void cannotManageTransferPodWithPodsManage() {
    mockHasRight(PODS_MANAGE, transferPod.getReceivingFacilityId(), transferPod.getProgramId(),
        null);
    expectException(TRANSFERS_RECEIVE);

    permissionService.canManagePod(transferPod);
  }

  @Test
  public void cannotManageTransferPodWithTransfersView() {
    mockHasRight(TRANSFERS_VIEW, null, null, transferPod.getReceivingFacilityId());
    expectException(TRANSFERS_RECEIVE);

    permissionService.canManagePod(transferPod);
  }

  @Test
  public void cannotCancelOrderWithTransfersSend() {
    mockTransferRights(order.getSupplyingFacilityId());
    expectException(ORDERS_EDIT);

    permissionService.canCancelOrder(order);
  }

  @Test
  public void cannotViewPodWithTransferRights() {
    mockTransferRights(pod.getReceivingFacilityId(), pod.getSupplyingFacilityId());
    expectException(PODS_MANAGE, PODS_VIEW, SHIPMENTS_EDIT);

    permissionService.canViewPod(pod);
  }

  @Test
  public void cannotViewShipmentWithTransferRights() {
    mockTransferRights(order.getSupplyingFacilityId(), order.getRequestingFacilityId());
    expectException(SHIPMENTS_VIEW, SHIPMENTS_EDIT);

    permissionService.canViewShipment(shipment);
  }

  @Test
  public void cannotViewShipmentDraftWithTransferRights() {
    mockTransferRights(order.getSupplyingFacilityId(), order.getRequestingFacilityId());
    expectException(SHIPMENTS_VIEW, SHIPMENTS_EDIT);

    permissionService.canViewShipmentDraft(new ShipmentDraftDataBuilder().withOrder(order).build());
  }

  @Test
  public void cannotManagePodWithTransfersReceive() {
    mockHasRight(TRANSFERS_RECEIVE, null, null, pod.getReceivingFacilityId());
    expectException(PODS_MANAGE);

    permissionService.canManagePod(pod);
  }

  @Test
  public void canViewTransferPodWithTransfersViewAtReceivingFacility() {
    mockHasRight(TRANSFERS_VIEW, null, null, transferPod.getReceivingFacilityId());

    permissionService.canViewPod(transferPod);
  }

  @Test
  public void canViewTransferPodWithTransfersSendAtSupplyingFacility() {
    mockHasRight(TRANSFERS_SEND, null, null, transferPod.getSupplyingFacilityId());

    permissionService.canViewPod(transferPod);
  }

  @Test
  public void cannotViewTransferPodWithPodsView() {
    mockHasRight(PODS_VIEW, transferPod.getReceivingFacilityId(), transferPod.getProgramId(),
        null);
    expectTransferViewException();

    permissionService.canViewPod(transferPod);
  }

  @Test
  public void canEditTransferShipmentWithTransfersSend() {
    mockHasRight(TRANSFERS_SEND, null, null, transfer.getSupplyingFacilityId());

    permissionService.canEditShipment(transferShipmentDto);

    verifyRight(TRANSFERS_SEND, null, null, transfer.getSupplyingFacilityId());
  }

  @Test
  public void cannotEditTransferShipmentWithShipmentsEdit() {
    mockHasRight(SHIPMENTS_EDIT, null, null, transfer.getSupplyingFacilityId());
    expectException(TRANSFERS_SEND);

    permissionService.canEditShipment(transferShipmentDto);
  }

  @Test
  public void cannotEditShipmentWithTransfersSend() {
    mockHasRight(TRANSFERS_SEND, null, null, order.getSupplyingFacilityId());
    expectException(SHIPMENTS_EDIT);

    permissionService.canEditShipment(shipmentDto);
  }

  @Test
  public void canEditTransferShipmentDraftWithTransfersSend() {
    mockHasRight(TRANSFERS_SEND, null, null, transfer.getSupplyingFacilityId());

    permissionService.canEditShipmentDraft(transferDraft);

    verifyRight(TRANSFERS_SEND, null, null, transfer.getSupplyingFacilityId());
  }

  @Test
  public void cannotEditTransferShipmentDraftWithShipmentsEdit() {
    mockHasRight(SHIPMENTS_EDIT, null, null, transfer.getSupplyingFacilityId());
    expectException(TRANSFERS_SEND);

    permissionService.canEditShipmentDraft(transferDraft);
  }

  @Test
  public void canViewTransferShipmentWithTransfersView() {
    mockHasRight(TRANSFERS_VIEW, null, null, transfer.getSupplyingFacilityId());

    permissionService.canViewShipment(transferShipment);
  }

  @Test
  public void cannotViewTransferShipmentWithShipmentsView() {
    mockHasRight(SHIPMENTS_VIEW, null, null, transfer.getSupplyingFacilityId());
    expectTransferViewException();

    permissionService.canViewShipment(transferShipment);
  }

  @Test
  public void canViewTransferShipmentDraftWithTransfersSend() {
    mockHasRight(TRANSFERS_SEND, null, null, transfer.getSupplyingFacilityId());

    permissionService.canViewShipmentDraft(transfer);
  }

  @Test
  public void cannotViewTransferShipmentDraftWithShipmentsEdit() {
    mockHasRight(SHIPMENTS_EDIT, null, null, transfer.getSupplyingFacilityId());
    expectTransferViewException();

    permissionService.canViewShipmentDraft(transfer);
  }

  @Test
  public void canManageShipment() {
    mockHasRight(SHIPMENTS_EDIT, null, null, order.getSupplyingFacilityId());

    permissionService.canEditShipment(shipmentDto);

    verifyRight(SHIPMENTS_EDIT, null, null, order.getSupplyingFacilityId());
  }

  @Test
  public void cannotManageShipmentWhenUserHasNoRights() {
    expectException(SHIPMENTS_EDIT);

    permissionService.canEditShipment(shipmentDto);
  }

  @Test
  public void cannotManageShipmentWhenOrderIsNotFound() {
    mockHasRight(ORDERS_EDIT, null, null, order.getSupplyingFacilityId());
    when(orderRepository.findById(order.getId())).thenReturn(Optional.empty());

    exception.expect(ValidationException.class);
    exception.expect(hasProperty("params", arrayContaining(order.getId().toString())));
    exception.expectMessage(ORDER_NOT_FOUND);

    permissionService.canEditShipment(shipmentDto);
  }

  @Test
  public void canViewShipment() {
    mockHasRight(SHIPMENTS_VIEW, null, null, order.getSupplyingFacilityId());

    permissionService.canViewShipment(shipment);

    verifyRight(SHIPMENTS_VIEW, null, null, order.getSupplyingFacilityId());
  }

  @Test
  public void canViewShipmentWithEditRight() {
    mockHasRight(SHIPMENTS_EDIT, null, null, order.getSupplyingFacilityId());

    permissionService.canViewShipment(shipment);

    verifyRight(SHIPMENTS_EDIT, null, null, order.getSupplyingFacilityId());
  }

  @Test
  public void cannotViewShipmentWhenUserHasNoRights() {
    expectException(SHIPMENTS_VIEW, SHIPMENTS_EDIT);

    permissionService.canViewShipment(shipment);
  }

  private void mockTransferRights(UUID... facilities) {
    for (UUID facility : facilities) {
      for (String right : Arrays.asList(
          TRANSFERS_VIEW, TRANSFERS_REQUEST, TRANSFERS_SEND, TRANSFERS_RECEIVE)) {
        mockHasRight(right, null, null, facility);
      }
    }
  }

  private void mockHasRight(String rightName, UUID facility, UUID program,
                            UUID warehouse) {
    when(userReferenceDataService
        .hasRight(user.getId(), rightsMap.get(rightName).getId(), program, facility, warehouse))
        .thenReturn(new ResultDto<>(true));
  }

  private void expectException(String rightName) {
    exception.expect(MissingPermissionException.class);
    exception.expect(hasProperty("params", arrayContaining(rightName)));
    exception.expectMessage(PERMISSION_MISSING);
  }

  private void expectException(String... rightNames) {
    exception.expect(MissingPermissionException.class);
    exception.expect(hasProperty("params", arrayContaining(String.join(", ", rightNames))));
    exception.expectMessage(PERMISSIONS_MISSING);
  }

  private void expectTransferViewException() {
    expectException(TRANSFERS_VIEW, TRANSFERS_REQUEST, TRANSFERS_SEND, TRANSFERS_RECEIVE);
  }

  private void verifyRight(String rightName, UUID facility, UUID program,
                           UUID warehouse) {
    verify(authenticationHelper, atLeastOnce()).getCurrentUser();
    verify(authenticationHelper).getRight(rightName);
    verify(userReferenceDataService).hasRight(
        user.getId(), rightsMap.get(rightName).getId(), program, facility, warehouse
    );
  }

}

