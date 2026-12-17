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

package org.openlmis.fulfillment.repository.custom.impl;

import static java.util.Collections.emptyList;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;
import org.openlmis.fulfillment.domain.OrderType;
import org.openlmis.fulfillment.domain.ProofOfDelivery;
import org.openlmis.fulfillment.repository.custom.ProofOfDeliveryRepositoryCustom;
import org.openlmis.fulfillment.util.Pagination;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public class ProofOfDeliveryRepositoryImpl implements ProofOfDeliveryRepositoryCustom {

  private static final String POD_SELECT = "SELECT DISTINCT p"
      + " FROM ProofOfDelivery AS p"
      + " INNER JOIN FETCH p.shipment AS s"
      + " INNER JOIN FETCH s.order AS o"
      + " LEFT JOIN FETCH p.lineItems";

  private static final String POD_ID_SELECT = "SELECT p.id"
      + " FROM ProofOfDelivery AS p"
      + " INNER JOIN p.shipment AS s"
      + " INNER JOIN s.order AS o";

  private static final String POD_COUNT = "SELECT DISTINCT COUNT(*)"
      + " FROM ProofOfDelivery AS p"
      + " INNER JOIN p.shipment AS s"
      + " INNER JOIN s.order AS o";

  private static final String WHERE = "WHERE";
  private static final String AND = " AND ";
  private static final String OR = " OR ";
  private static final String ASC = "ASC";
  private static final String DESC = "DESC";
  private static final String ORDER_BY = "ORDER BY";
  private static final String WITH_SHIPMENT_ID = "s.id = :shipmentId";
  private static final String WITH_ORDER_ID = "o.id = :orderId";
  private static final String WITH_ORDER_TYPES = "o.type IN (:orderTypes)";
  private static final String WITH_RECEIVING_FACILITIES =
      "o.receivingFacilityId IN (:receivingFacilityIds)";
  private static final String WITH_SUPPLYING_FACILITIES =
      "o.supplyingFacilityId IN (:supplyingFacilityIds)";
  private static final String WITH_PROGRAM_IDS =
      "o.programId IN (:programIds)";
  private static final String WITH_TRANSFER_RECEIVING_FACILITIES =
      "o.receivingFacilityId IN (:transferReceivingFacilityIds)";
  private static final String WITH_TRANSFER_SUPPLYING_FACILITIES =
      "o.supplyingFacilityId IN (:transferSupplyingFacilityIds)";
  private static final String IS_TRANSFER = "o.type IN (:transferTypes)";
  private static final String NOT_TRANSFER = "o.type NOT IN (:transferTypes)";

  @PersistenceContext
  private EntityManager entityManager;

  /**
   * This method retrieves all Proofs of Delivery (PODs) matching the provided parameters.
   * The receiving and supplying facility IDs are used in `OR` clauses to match the associated
   * facilities. The standard facility and program IDs match PODs of orders that are not
   * transfers; the transfer facility IDs match PODs of transfer orders, whatever their program.
   * With no facility IDs at all the facilities are not filtered.
   *
   * @param shipmentId           UUID of the associated shipment.
   * @param orderId              UUID of the associated order.
   * @param orderTypes           Types of the associated order.
   * @param receivingFacilityIds List of UUIDs of receiving facilities in the associated order.
   * @param supplyingFacilityIds List of UUIDs of supplying facilities in the associated order.
   * @param programIds           List of UUIDs of programs associated with the order.
   * @param transferReceivingFacilityIds UUIDs of receiving facilities of transfer orders.
   * @param transferSupplyingFacilityIds UUIDs of supplying facilities of transfer orders.
   * @param pageable             Pagination parameters to limit the result set.
   * @return A list of Proofs of Delivery (PODs) matching the provided parameters.
   */
  public Page<ProofOfDelivery> search(
      UUID shipmentId,
      UUID orderId,
      Set<OrderType> orderTypes,
      Set<UUID> receivingFacilityIds,
      Set<UUID> supplyingFacilityIds,
      Set<UUID> programIds,
      Set<UUID> transferReceivingFacilityIds,
      Set<UUID> transferSupplyingFacilityIds,
      Pageable pageable
  ) {
    TypedQuery<Long> countQuery = prepareQuery(
        POD_COUNT, shipmentId, orderId, orderTypes, receivingFacilityIds, supplyingFacilityIds,
        programIds, transferReceivingFacilityIds, transferSupplyingFacilityIds, pageable,
        Long.class
    );
    Long count = countQuery.getSingleResult();

    if (count > 0) {
      TypedQuery<UUID> idQuery = prepareQuery(
          POD_ID_SELECT, shipmentId, orderId, orderTypes, receivingFacilityIds,
          supplyingFacilityIds, programIds, transferReceivingFacilityIds,
          transferSupplyingFacilityIds, pageable, UUID.class
      );

      List<UUID> ids = idQuery
          .setMaxResults(pageable.getPageSize())
          .setFirstResult(Math.toIntExact(pageable.getOffset()))
          .getResultList();

      return Pagination.getPage(retrieveProofsOfDelivery(ids), pageable, count);
    }

    return Pagination.getPage(emptyList(), pageable, count);
  }

  private List<ProofOfDelivery> retrieveProofsOfDelivery(List<UUID> ids) {
    if (ids.isEmpty()) {
      return emptyList();
    }

    List<ProofOfDelivery> pods = entityManager
        .createQuery(POD_SELECT + " " + WHERE + " p.id IN (:ids)", ProofOfDelivery.class)
        .setParameter("ids", ids)
        .getResultList();

    Map<UUID, ProofOfDelivery> podById = pods
        .stream()
        .collect(toMap(ProofOfDelivery::getId, identity(), (left, right) -> left));

    return ids
        .stream()
        .map(podById::get)
        .filter(Objects::nonNull)
        .collect(toList());
  }

  private <T> TypedQuery<T> prepareQuery(
      String select,
      UUID shipmentId,
      UUID orderId,
      Set<OrderType> orderTypes,
      Set<UUID> receivingFacilityIds,
      Set<UUID> supplyingFacilityIds,
      Set<UUID> programIds,
      Set<UUID> transferReceivingFacilityIds,
      Set<UUID> transferSupplyingFacilityIds,
      Pageable pageable,
      Class<T> resultClass
  ) {
    Map<String, Object> params = new HashMap<>();
    List<String> whereClauses = buildWhereClauses(
        shipmentId, orderId, orderTypes, receivingFacilityIds, supplyingFacilityIds, programIds,
        transferReceivingFacilityIds, transferSupplyingFacilityIds, params
    );

    String query = buildQuery(select, whereClauses, pageable);

    TypedQuery<T> typedQuery = entityManager.createQuery(query, resultClass);
    params.forEach(typedQuery::setParameter);

    return typedQuery;
  }

  private List<String> buildWhereClauses(
      UUID shipmentId,
      UUID orderId,
      Set<OrderType> orderTypes,
      Set<UUID> receivingFacilityIds,
      Set<UUID> supplyingFacilityIds,
      Set<UUID> programIds,
      Set<UUID> transferReceivingFacilityIds,
      Set<UUID> transferSupplyingFacilityIds,
      Map<String, Object> params
  ) {
    List<String> whereClauses = new ArrayList<>();

    addCondition(whereClauses, params, shipmentId, "shipmentId", WITH_SHIPMENT_ID);
    addCondition(whereClauses, params, orderId, "orderId", WITH_ORDER_ID);
    addCondition(whereClauses, params, orderTypes, "orderTypes", WITH_ORDER_TYPES);

    List<String> standardConditions = new ArrayList<>();
    addCondition(standardConditions, params, receivingFacilityIds,
        "receivingFacilityIds", WITH_RECEIVING_FACILITIES);
    addCondition(standardConditions, params, supplyingFacilityIds,
        "supplyingFacilityIds", WITH_SUPPLYING_FACILITIES);

    List<String> transferConditions = new ArrayList<>();
    addCondition(transferConditions, params, transferReceivingFacilityIds,
        "transferReceivingFacilityIds", WITH_TRANSFER_RECEIVING_FACILITIES);
    addCondition(transferConditions, params, transferSupplyingFacilityIds,
        "transferSupplyingFacilityIds", WITH_TRANSFER_SUPPLYING_FACILITIES);

    if (standardConditions.isEmpty() && transferConditions.isEmpty()) {
      addCondition(whereClauses, params, programIds, "programIds", WITH_PROGRAM_IDS);
      return whereClauses;
    }

    // the program filter comes from the standard rights only: transfer rights carry no program
    List<String> branches = new ArrayList<>();
    if (!standardConditions.isEmpty()) {
      List<String> standard = new ArrayList<>();
      standard.add(NOT_TRANSFER);
      standard.add("(" + String.join(OR, standardConditions) + ")");
      addCondition(standard, params, programIds, "programIds", WITH_PROGRAM_IDS);
      branches.add("(" + String.join(AND, standard) + ")");
    }
    if (!transferConditions.isEmpty()) {
      branches.add("(" + IS_TRANSFER + AND + "(" + String.join(OR, transferConditions) + "))");
    }
    params.put("transferTypes", OrderType.TRANSFER_TYPES);
    whereClauses.add("(" + String.join(OR, branches) + ")");
    return whereClauses;
  }

  private void addCondition(
      List<String> whereClauses,
      Map<String, Object> params,
      Object paramValue,
      String paramName,
      String condition
  ) {
    if (isParamValuePresent(paramValue)) {
      whereClauses.add(condition);
      params.put(paramName, paramValue);
    }
  }

  private boolean isParamValuePresent(Object paramValue) {
    return paramValue != null
        && !(paramValue instanceof Collection
        && ((Collection<?>) paramValue).isEmpty());
  }

  private String buildQuery(
      String select,
      List<String> whereClauses,
      Pageable pageable
  ) {
    List<String> sql = new ArrayList<>();
    sql.add(select);

    if (!whereClauses.isEmpty()) {
      sql.add(WHERE);
      sql.add(String.join(AND, whereClauses));
    }

    if (select.equals(POD_ID_SELECT)) {
      sql.add(ORDER_BY);
      sql.add(getOrderPredicate(pageable));
    }

    return String.join(" ", sql);
  }

  private String getOrderPredicate(Pageable pageable) {
    List<String> orderPredicates = new ArrayList<>();

    for (Sort.Order order : pageable.getSort()) {
      String direction = order.getDirection().isAscending() ? ASC : DESC;
      orderPredicates.add("p." + order.getProperty() + " " + direction);
    }

    // the identifiers are paged in the database, so the order has to be total
    orderPredicates.add("p.id");

    return String.join(",", orderPredicates);
  }
}
