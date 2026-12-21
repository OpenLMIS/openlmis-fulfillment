/*
 * This program is part of the OpenLMIS logistics management information system platform software.
 * Copyright © 2026 VillageReach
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

package org.openlmis.fulfillment.domain;

import static org.openlmis.fulfillment.i18n.MessageKeys.ORDER_INVALID_TYPE;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.openlmis.fulfillment.web.ValidationException;

/**
 * How an order came to exist. Stored on {@link Order} so that consumers can tell transfers apart
 * from requisition-based and requisition-less orders without inspecting other fields.
 */
public enum OrderType {
  /** Created from an approved requisition (has an externalId). */
  REQUISITION,
  /** Created manually through the requisition-less order endpoints. */
  REQUISITION_LESS,
  /** A facility requests stock from a transfer partner. */
  TRANSFER_REQUEST,
  /** A facility pushes stock to a transfer partner without a prior request. */
  TRANSFER_PUSH;

  /** The types of stock transfers between facilities, checked against the transfer rights. */
  public static final Set<OrderType> TRANSFER_TYPES =
      Collections.unmodifiableSet(EnumSet.of(TRANSFER_REQUEST, TRANSFER_PUSH));

  /**
   * Converts each of the given names to an order type, ignoring case and blank values. Used by
   * the search endpoints' <strong>type</strong> parameter.
   *
   * @param names order type names, may be null
   * @return the order types, or {@code null} if no name was given
   * @throws ValidationException if a name is not an order type.
   */
  public static Set<OrderType> fromNames(Collection<String> names) {
    if (names == null || names.isEmpty()) {
      return null;
    }

    return names.stream()
        .filter(StringUtils::isNotBlank)
        .map(OrderType::fromName)
        .collect(Collectors.toSet());
  }

  private static OrderType fromName(String name) {
    return Stream.of(values())
        .filter(orderType -> orderType.name().equalsIgnoreCase(name.trim()))
        .findFirst()
        .orElseThrow(() -> new ValidationException(ORDER_INVALID_TYPE, name));
  }
}
