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

package org.openlmis.fulfillment.repository;

import static com.google.common.collect.Sets.newHashSet;
import static java.util.Arrays.asList;
import static java.util.Collections.singleton;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.javers.common.collections.Sets.asSet;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThat;
import static org.junit.Assert.assertTrue;

import com.google.common.collect.Lists;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.Test;
import org.openlmis.fulfillment.OrderDataBuilder;
import org.openlmis.fulfillment.domain.BaseEntity;
import org.openlmis.fulfillment.domain.Order;
import org.openlmis.fulfillment.domain.OrderStatus;
import org.openlmis.fulfillment.domain.OrderType;
import org.openlmis.fulfillment.repository.custom.PermittedFacilities;
import org.openlmis.fulfillment.service.OrderSearchParams;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.repository.CrudRepository;

@SuppressWarnings({"PMD.TooManyMethods"})
public class OrderRepositoryIntegrationTest extends BaseCrudRepositoryIntegrationTest<Order> {

  @Autowired
  private OrderRepository orderRepository;

  Pageable pageable = PageRequest.of(0, 10);

  @Override
  protected CrudRepository<Order, UUID> getRepository() {
    return orderRepository;
  }

  @Override
  protected Order generateInstance() {
    return generateInstance(OrderStatus.FULFILLING);
  }

  private Order generateInstance(OrderStatus status) {
    return generateInstance(status, UUID.randomUUID(), UUID.randomUUID());
  }

  private Order generateInstance(UUID supplyingFacilityId) {
    return generateInstance(OrderStatus.FULFILLING, supplyingFacilityId, UUID.randomUUID());
  }

  private Order generateInstance(UUID supplyingFacilityId, UUID requestingFacilityId) {
    return generateInstance(OrderStatus.FULFILLING, supplyingFacilityId, requestingFacilityId);
  }

  private Order generateInstance(OrderStatus status, UUID supplyingFacilityId,
      UUID requestingFacilityId) {
    return new OrderDataBuilder()
        .withoutId()
        .withoutLineItems()
        .withStatus(status)
        .withSupplyingFacilityId(supplyingFacilityId)
        .withRequestingFacilityId(requestingFacilityId)
        .build();
  }

  private Order generateInstance(OrderType type, UUID supplyingFacilityId,
      UUID requestingFacilityId) {
    return new OrderDataBuilder()
        .withoutId()
        .withoutLineItems()
        .withExternalId(null)
        .withType(type)
        .withSupplyingFacilityId(supplyingFacilityId)
        .withRequestingFacilityId(requestingFacilityId)
        .build();
  }

  @Test
  public void shouldDeriveTypeFromExternalIdWhenNotSet() {
    Order requisitionOrder = orderRepository.save(new OrderDataBuilder()
        .withoutId().withoutLineItems().withType(null).build());
    final Order requisitionLessOrder = orderRepository.save(new OrderDataBuilder()
        .withoutId().withoutLineItems().withType(null).withExternalId(null).build());

    assertThat(requisitionOrder.getType(), is(OrderType.REQUISITION));
    assertThat(requisitionLessOrder.getType(), is(OrderType.REQUISITION_LESS));
  }

  @Test
  public void shouldKeepTypeSetExplicitly() {
    Order transferRequest = orderRepository.save(new OrderDataBuilder()
        .withoutId().withoutLineItems().withExternalId(null)
        .withType(OrderType.TRANSFER_REQUEST).build());

    assertThat(orderRepository.findById(transferRequest.getId()).get().getType(),
        is(OrderType.TRANSFER_REQUEST));
  }

  @Test
  public void testDeleteWithLine() {
    Order instance = new OrderDataBuilder().withoutId().build();
    assertNotNull(instance);

    instance = orderRepository.save(instance);
    assertInstance(instance);
    instance.forEachLine(line -> assertNotNull(line.getId()));

    UUID instanceId = instance.getId();

    orderRepository.deleteById(instanceId);

    assertFalse(orderRepository.existsById(instanceId));
  }

  @Test
  public void shouldFindOrderByParameters() {
    Order one = orderRepository.save(generateInstance(OrderStatus.ORDERED));
    Order two = orderRepository.save(generateInstance(OrderStatus.READY_TO_PACK));
    Order three = orderRepository.save(generateInstance(OrderStatus.FULFILLING));
    Order four = orderRepository.save(generateInstance(OrderStatus.TRANSFER_FAILED));
    Order five = orderRepository.save(generateInstance(OrderStatus.SHIPPED));

    HashSet<UUID> availableRequestingFacilities = newHashSet(one.getRequestingFacilityId(),
        two.getRequestingFacilityId(),
        three.getRequestingFacilityId(), four.getRequestingFacilityId(),
        five.getRequestingFacilityId());
    OrderSearchParams params = new OrderSearchParams();
    Page<Order> page = orderRepository
        .searchOrders(params, null, pageable, standardRights(null, availableRequestingFacilities));
    assertSearchOrders(page, one, two, three, four, five);

    page = orderRepository.searchOrders(params, null, PageRequest.of(1, 2),
        standardRights(null, availableRequestingFacilities));
    assertSearchOrders(page, three, four);

    params.setProgramId(three.getProgramId());
    page = orderRepository.searchOrders(params, null, pageable,
        standardRights(null, Collections.singleton(three.getRequestingFacilityId())));
    assertSearchOrders(page, three);

    params.setProgramId(null);
    page = orderRepository
        .searchOrders(params, asSet(four.getProcessingPeriodId()), pageable,
            standardRights(null, Collections.singleton(four.getRequestingFacilityId())));
    assertSearchOrders(page, four);

    page = orderRepository
        .searchOrders(params,
            asSet(four.getProcessingPeriodId(), five.getProcessingPeriodId()), pageable,
                standardRights(null,
                    asSet(four.getRequestingFacilityId(), five.getRequestingFacilityId())));
    assertSearchOrders(page, four, five);

    params.setStatus(newHashSet(five.getStatus().name()));
    page = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(null, Collections.singleton(five.getRequestingFacilityId())));
    assertSearchOrders(page, five);

    params.setStatus(newHashSet(one.getStatus().name(), four.getStatus().name()));
    page = orderRepository.searchOrders(params, null, pageable,
        standardRights(null,
            newHashSet(one.getRequestingFacilityId(), four.getRequestingFacilityId())));
    assertSearchOrders(page, one, four);

    params.setStatus(null);
    params.setSupplyingFacilityId(one.getSupplyingFacilityId());
    params.setProgramId(one.getProgramId());
    page = orderRepository.searchOrders(
        params, null, pageable,
            standardRights(null, Collections.singleton(one.getRequestingFacilityId())));
    assertSearchOrders(page, one);

    params.setSupplyingFacilityId(two.getSupplyingFacilityId());
    params.setRequestingFacilityId(two.getRequestingFacilityId());
    params.setProgramId(two.getProgramId());
    page = orderRepository.searchOrders(
        params, null, pageable,
            standardRights(null, Collections.singleton(two.getRequestingFacilityId())));
    assertSearchOrders(page, two);

    params.setSupplyingFacilityId(null);
    page = orderRepository.searchOrders(
        params, null, pageable,
            standardRights(null, Collections.singleton(two.getRequestingFacilityId())));
    assertSearchOrders(page, two);

    params.setRequisitionless(Boolean.TRUE);
    page = orderRepository.searchOrders(
        params, null, pageable);
    assertSearchOrders(page);
  }

  @Test
  public void shouldFindOrdersByType() {
    final Order requisitionOrder = orderRepository.save(generateInstance());
    final Order requisitionLessOrder = orderRepository.save(new OrderDataBuilder()
        .withoutId().withoutLineItems().withExternalId(null)
        .withType(OrderType.REQUISITION_LESS).build());
    Order transferRequest = orderRepository.save(new OrderDataBuilder()
        .withoutId().withoutLineItems().withExternalId(null)
        .withType(OrderType.TRANSFER_REQUEST).build());

    OrderSearchParams params = new OrderSearchParams();
    params.setType(newHashSet(OrderType.TRANSFER_REQUEST.name()));
    assertSearchOrders(orderRepository.searchOrders(params, null, pageable), transferRequest);

    params.setType(newHashSet(OrderType.REQUISITION.name(), OrderType.REQUISITION_LESS.name()));
    assertSearchOrders(orderRepository.searchOrders(params, null, pageable),
        requisitionOrder, requisitionLessOrder);

    // transfers have no externalId, but they are not requisition-less orders
    params.setType(null);
    params.setRequisitionless(true);
    assertSearchOrders(orderRepository.searchOrders(params, null, pageable),
        requisitionLessOrder);

    params.setRequisitionless(false);
    assertSearchOrders(orderRepository.searchOrders(params, null, pageable),
        requisitionOrder);
  }

  @Test
  public void shouldFindTransfersOnlyByTransferRights() {
    final UUID supplying = UUID.randomUUID();
    final UUID requesting = UUID.randomUUID();
    final Order requisitionLess = orderRepository.save(generateInstance(
        OrderType.REQUISITION_LESS, supplying, requesting));
    final Order transferRequest = orderRepository.save(generateInstance(
        OrderType.TRANSFER_REQUEST, supplying, requesting));
    final Order transferPush = orderRepository.save(generateInstance(
        OrderType.TRANSFER_PUSH, supplying, requesting));
    OrderSearchParams params = new OrderSearchParams();

    assertSearchOrders(orderRepository.searchOrders(params, null, pageable,
        new PermittedFacilities(singleton(supplying), singleton(requesting), null, null)),
        requisitionLess);
    assertSearchOrders(orderRepository.searchOrders(params, null, pageable,
        new PermittedFacilities(null, null, singleton(supplying), null)),
        transferRequest, transferPush);
    assertSearchOrders(orderRepository.searchOrders(params, null, pageable,
        new PermittedFacilities(null, null, null, singleton(requesting))),
        transferRequest, transferPush);

    Page<Order> both = orderRepository.searchOrders(params, null, pageable,
        new PermittedFacilities(singleton(supplying), null, null, singleton(requesting)));
    assertSearchOrders(both, requisitionLess, transferRequest, transferPush);
    assertEquals(3, both.getTotalElements());
  }

  @Test
  public void shouldCountTransfersOnlyByTransferRights() {
    final UUID supplying = UUID.randomUUID();
    final UUID requesting = UUID.randomUUID();
    orderRepository.save(generateInstance(OrderType.REQUISITION, supplying, requesting));
    orderRepository.save(generateInstance(OrderType.TRANSFER_REQUEST, supplying, requesting));
    OrderSearchParams params = new OrderSearchParams();

    assertEquals(Long.valueOf(1), orderRepository.countOrders(params, null,
        new PermittedFacilities(singleton(supplying), null, null, null)));
    assertEquals(Long.valueOf(1), orderRepository.countOrders(params, null,
        new PermittedFacilities(null, null, null, singleton(requesting))));
    assertEquals(Long.valueOf(2), orderRepository.countOrders(params, null,
        new PermittedFacilities(null, singleton(requesting), singleton(supplying), null)));
  }

  @Test
  public void shouldFindRequisitionless() {
    OrderSearchParams params = new OrderSearchParams();
    params.setRequisitionless(true);
    Order requisitionlessOrder = orderRepository.save(generateRequisitionlessOrder());
    orderRepository.save(generateInstance());
    orderRepository.save(generateInstance());

    Page<Order> page = orderRepository
        .searchOrders(params, null, pageable);
    assertSearchOrders(page, requisitionlessOrder);
  }

  @Test
  public void shouldFindOrdersAndIgnoreRights() {
    orderRepository.save(generateInstance(OrderStatus.ORDERED));
    orderRepository.save(generateInstance(OrderStatus.READY_TO_PACK));
    orderRepository.save(generateInstance(OrderStatus.FULFILLING));

    OrderSearchParams orderSearchParams = new OrderSearchParams();
    Page<Order> list = orderRepository
        .searchOrders(orderSearchParams, null, pageable);
    assertEquals(3, list.getNumberOfElements());
  }

  @Test
  public void shouldReturnEmptyPageIfUserHasNoRightForSupplyingFacilityAndRequestingFacility() {
    orderRepository.save(generateInstance(OrderStatus.ORDERED));
    orderRepository.save(generateInstance(OrderStatus.READY_TO_PACK));
    orderRepository.save(generateInstance(OrderStatus.FULFILLING));

    OrderSearchParams orderSearchParams = new OrderSearchParams();
    Page<Order> list = orderRepository.searchOrders(orderSearchParams, null, pageable,
        standardRights(Collections.emptySet(), Collections.emptySet()));
    assertEquals(0, list.getNumberOfElements());
  }

  @Test
  public void shouldFindOrdersBySupplyingFacility() {
    Order one = prepareOrdersForSearchByFacility();

    OrderSearchParams params = new OrderSearchParams();
    params.setSupplyingFacilityId(one.getSupplyingFacilityId());
    Page<Order> list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.singleton(one.getSupplyingFacilityId()),
                Collections.emptySet()));
    assertSearchOrders(list, one);

    list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.emptySet(),
                Collections.singleton(one.getRequestingFacilityId())));
    assertSearchOrders(list, one);
  }

  @Test
  public void shouldNotFindOrdersBySupplyingFacilityIfNoRightsForOrder() {
    Order one = prepareOrdersForSearchByFacility();

    OrderSearchParams params = new OrderSearchParams();
    params.setSupplyingFacilityId(one.getSupplyingFacilityId());
    Page<Order> list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.singleton(UUID.randomUUID()),
                Collections.singleton(UUID.randomUUID())));
    assertEquals(0, list.getNumberOfElements());
    list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.emptySet(), Collections.singleton(UUID.randomUUID())));
    assertEquals(0, list.getNumberOfElements());
    list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.singleton(UUID.randomUUID()), Collections.emptySet()));
    assertEquals(0, list.getNumberOfElements());
  }

  @Test
  public void shouldFindOrdersByRequestingFacility() {
    Order one = prepareOrdersForSearchByFacility();

    OrderSearchParams params = new OrderSearchParams();
    params.setRequestingFacilityId(one.getRequestingFacilityId());

    Page<Order> list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.singleton(one.getSupplyingFacilityId()),
                Collections.emptySet()));
    assertSearchOrders(list, one);

    list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.emptySet(),
                Collections.singleton(one.getRequestingFacilityId())));
    assertSearchOrders(list, one);
  }

  @Test
  public void shouldNotFindOrdersByRequestingFacilityIfNoRightsForOrder() {
    Order one = prepareOrdersForSearchByFacility();

    OrderSearchParams params = new OrderSearchParams();
    params.setRequestingFacilityId(one.getRequestingFacilityId());
    Page<Order> list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.singleton(UUID.randomUUID()),
                Collections.singleton(UUID.randomUUID())));
    assertEquals(0, list.getNumberOfElements());
    list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.emptySet(), Collections.singleton(UUID.randomUUID())));
    assertEquals(0, list.getNumberOfElements());
    list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.singleton(UUID.randomUUID()), Collections.emptySet()));
    assertEquals(0, list.getNumberOfElements());
  }

  @Test
  public void shouldFindOrdersByRequestingAndSupplyingFacility() {
    Order one = prepareOrdersForSearchByFacility();

    OrderSearchParams params = new OrderSearchParams();
    params.setRequestingFacilityId(one.getRequestingFacilityId());
    params.setSupplyingFacilityId(one.getSupplyingFacilityId());
    Page<Order> list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.singleton(one.getSupplyingFacilityId()),
                Collections.emptySet()));
    assertSearchOrders(list, one);

    list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.emptySet(),
                Collections.singleton(one.getRequestingFacilityId())));
    assertSearchOrders(list, one);
  }

  @Test
  public void shouldNotFindOrdersByRequestingAndSupplyingFacilityForWrongFacility() {
    Order one = prepareOrdersForSearchByFacility();
    Order two = orderRepository.save(generateInstance(OrderStatus.ORDERED));

    OrderSearchParams params = new OrderSearchParams();
    params.setRequestingFacilityId(one.getRequestingFacilityId());
    params.setSupplyingFacilityId(two.getSupplyingFacilityId());

    Page<Order> list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(newHashSet(one.getSupplyingFacilityId(),
            two.getSupplyingFacilityId()), Collections.emptySet()));
    assertEquals(0, list.getNumberOfElements());

    params.setRequestingFacilityId(two.getRequestingFacilityId());
    params.setSupplyingFacilityId(one.getSupplyingFacilityId());

    list = orderRepository
        .searchOrders(params, null, pageable,
            standardRights(Collections.emptySet(),
                newHashSet(one.getRequestingFacilityId(), two.getRequestingFacilityId())));
    assertEquals(0, list.getNumberOfElements());
  }

  @Test
  public void shouldSort() {
    final Order one = orderRepository.save(generateInstance(OrderStatus.ORDERED));
    final Order two = orderRepository.save(generateInstance(OrderStatus.ORDERED));
    final Order three = orderRepository.save(generateInstance(OrderStatus.ORDERED));
    final Order four = orderRepository.save(generateInstance(OrderStatus.ORDERED));

    two.setCreatedDate(ZonedDateTime.of(2017, 3, 29, 0, 0, 0, 0, ZoneId.systemDefault()));
    four.setCreatedDate(ZonedDateTime.of(2017, 3, 29, 1, 0, 0, 0, ZoneId.systemDefault()));
    one.setCreatedDate(ZonedDateTime.of(2017, 3, 30, 0, 0, 0, 0, ZoneId.systemDefault()));
    three.setCreatedDate(ZonedDateTime.of(2017, 4, 1, 0, 0, 0, 0, ZoneId.systemDefault()));

    orderRepository.save(one);
    orderRepository.save(two);
    orderRepository.save(three);
    orderRepository.save(four);

    HashSet<UUID> availableSupplyingFacilities = newHashSet(one.getSupplyingFacilityId(),
        two.getSupplyingFacilityId(),
        three.getSupplyingFacilityId(), four.getSupplyingFacilityId());

    OrderSearchParams params = new OrderSearchParams();
    params.setStatus(newHashSet(OrderStatus.ORDERED.name()));
    Page<Order> result = orderRepository.searchOrders(params, null,
        PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdDate")),
            standardRights(availableSupplyingFacilities, null));

    assertEquals(4, result.getContent().size());
    // They should be returned from the most recent to the least recent
    assertTrue(result.getContent().get(0).getCreatedDate()
        .isAfter(result.getContent().get(1).getCreatedDate()));
    assertTrue(result.getContent().get(1).getCreatedDate()
        .isAfter(result.getContent().get(2).getCreatedDate()));
    assertTrue(result.getContent().get(2).getCreatedDate()
        .isAfter(result.getContent().get(3).getCreatedDate()));
  }

  @Test
  public void shouldRetrieveRequestingFacilities() {
    Order one = orderRepository.save(generateInstance());
    Order two = orderRepository.save(generateInstance());
    Order three = orderRepository.save(generateInstance());
    Order four = orderRepository.save(generateInstance());
    Order five = orderRepository.save(generateInstance());

    List<UUID> uuids = orderRepository.getRequestingFacilities(null);

    assertThat(uuids, hasSize(5));
    assertThat(uuids, hasItems(
        one.getRequestingFacilityId(), two.getRequestingFacilityId(),
        three.getRequestingFacilityId(), four.getRequestingFacilityId(),
        five.getRequestingFacilityId()));
  }

  @Test
  public void shouldRetrieveDistinctRequestingFacilities() {
    UUID requestingFacilityId = UUID.randomUUID();

    orderRepository.save(generateInstance(UUID.randomUUID(), requestingFacilityId));
    orderRepository.save(generateInstance(UUID.randomUUID(), requestingFacilityId));
    Order one = orderRepository.save(generateInstance(UUID.randomUUID(), requestingFacilityId));
    Order two = orderRepository.save(generateInstance(UUID.randomUUID()));
    Order three = orderRepository.save(generateInstance(UUID.randomUUID()));

    List<UUID> uuids = orderRepository.getRequestingFacilities(null);

    assertThat(uuids, hasSize(3));
    assertThat(uuids, hasItems(
        one.getRequestingFacilityId(), two.getRequestingFacilityId(),
        three.getRequestingFacilityId()));
  }

  @Test
  public void shouldRetrieveDistinctRequestingFacilitiesForGivenSupplyingFacility() {
    Order one = orderRepository.save(generateInstance());
    Order two = orderRepository.save(generateInstance());
    Order three = orderRepository.save(generateInstance());
    Order four = orderRepository.save(generateInstance());
    Order five = orderRepository.save(generateInstance());

    for (Order order : Lists.newArrayList(one, two, three, four, five)) {
      List<UUID> uuids = orderRepository
          .getRequestingFacilities(Collections.singletonList(order.getSupplyingFacilityId()));

      assertThat(uuids, hasSize(1));
      assertThat(uuids, hasItems(order.getRequestingFacilityId()));
    }
  }

  @Test
  public void shouldRetrieveRequestingFacilitiesForMultipleSupplyingFacilities() {
    Order one = orderRepository.save(generateInstance());
    Order two = orderRepository.save(generateInstance());
    Order three = orderRepository.save(generateInstance());
    Order four = orderRepository.save(generateInstance());
    Order five = orderRepository.save(generateInstance());
    Order six = orderRepository.save(generateInstance());

    for (Order order : Lists.newArrayList(one, two, three, four, five)) {
      List<UUID> uuids = orderRepository.getRequestingFacilities(asList(
          order.getSupplyingFacilityId(), six.getSupplyingFacilityId()));

      assertThat(uuids, hasSize(2));
      assertThat(uuids, hasItems(order.getRequestingFacilityId(), six.getRequestingFacilityId()));
    }
  }

  @Test
  public void shouldRetrieveOrderByOrderCode() {

    Order one = orderRepository.save(generateInstance());
    orderRepository.save(generateInstance());

    Order found = orderRepository.findByOrderCode(one.getOrderCode());
    assertThat(found, notNullValue());
    assertThat(found.getId(), is(one.getId()));
  }

  @Test
  public void shouldRetrieveOrderByExternalId() {
    Order one = orderRepository.save(generateInstance());
    orderRepository.save(generateInstance());

    Order found = orderRepository.findByExternalId(one.getExternalId());
    assertThat(found, notNullValue());
    assertThat(found.getId(), is(one.getId()));
  }

  @Test
  public void shouldCountOrderByParameters() {
    Order one = orderRepository.save(generateInstance(OrderStatus.ORDERED));
    Order two = orderRepository.save(generateInstance(OrderStatus.READY_TO_PACK));
    Order three = orderRepository.save(generateInstance(OrderStatus.FULFILLING));
    Order four = orderRepository.save(generateInstance(OrderStatus.TRANSFER_FAILED));
    Order five = orderRepository.save(generateInstance(OrderStatus.SHIPPED));

    HashSet<UUID> availableRequestingFacilities = newHashSet(one.getRequestingFacilityId(),
        two.getRequestingFacilityId(),
        three.getRequestingFacilityId(), four.getRequestingFacilityId(),
        five.getRequestingFacilityId());
    OrderSearchParams params = new OrderSearchParams();
    Long result = orderRepository
        .countOrders(params, null, standardRights(null, availableRequestingFacilities));
    assertEquals(result, Long.valueOf(5));
  }

  private static PermittedFacilities standardRights(Set<UUID> supplying,
      Set<UUID> requesting) {
    return new PermittedFacilities(supplying, requesting, null, null);
  }

  private Order prepareOrdersForSearchByFacility() {
    orderRepository.save(generateInstance(OrderStatus.ORDERED));
    orderRepository.save(generateInstance(OrderStatus.ORDERED));
    return orderRepository.save(generateInstance(OrderStatus.ORDERED));
  }

  private void assertSearchOrders(Page<Order> actual, Order... expected) {
    assertThat(actual.getContent(), hasSize(expected.length));

    Set<UUID> actualIds = getIds(actual.getContent().stream());
    Set<UUID> expectedIds = getIds(Stream.of(expected));

    assertThat(actualIds, hasSize(expected.length));
    assertThat(actualIds, equalTo(expectedIds));
  }

  private Set<UUID> getIds(Stream<Order> stream) {
    return stream.map(BaseEntity::getId).collect(Collectors.toSet());
  }

  private Order generateRequisitionlessOrder() {
    Order order = generateInstance(OrderStatus.SHIPPED);
    order.setExternalId(null);
    order.setType(OrderType.REQUISITION_LESS);
    return order;
  }

}
