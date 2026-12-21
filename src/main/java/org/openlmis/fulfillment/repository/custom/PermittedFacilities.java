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

package org.openlmis.fulfillment.repository.custom;

import java.util.Set;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import org.springframework.util.CollectionUtils;

/**
 * Facilities a user may see orders for, as supplying or requesting facility. Transfers are
 * matched only against the transfer sets, every other order only against the standard sets.
 */
@Getter
@AllArgsConstructor
@EqualsAndHashCode
@ToString
public final class PermittedFacilities {
  private final Set<UUID> standardSupplying;
  private final Set<UUID> standardRequesting;
  private final Set<UUID> transferSupplying;
  private final Set<UUID> transferRequesting;

  /**
   * Whether the user has no facility to search orders by, so the search can return nothing
   * without querying.
   */
  public boolean isEmpty() {
    return CollectionUtils.isEmpty(standardSupplying)
        && CollectionUtils.isEmpty(standardRequesting)
        && CollectionUtils.isEmpty(transferSupplying)
        && CollectionUtils.isEmpty(transferRequesting);
  }
}
