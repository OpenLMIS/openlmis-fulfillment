9.4.3-OLMIS-8457 (preview version for testing) / 2026-12-08
==================

New functionality added in a backwards-compatible manner:
* [OLMIS-8457](https://openlmis.atlassian.net/browse/OLMIS-8457): Stock reallocation and transfer requests between facilities in fulfillment
  * Orders have a new `type`: REQUISITION, REQUISITION_LESS, TRANSFER_REQUEST or TRANSFER_PUSH. Existing orders are REQUISITION when they have an `externalId` and REQUISITION_LESS otherwise.
  * GET `/api/orders` accepts a repeatable `type` parameter to filter orders by type. `requisitionless=true` now matches type REQUISITION_LESS only, so transfers are not listed as requisition-less orders.
  * New `GET /api/transfers/partners` lists the facilities a facility may transfer stock with: both a valid destination and a valid source must exist, with their geo affinity.
  * New `/api/transfers/requests` endpoints create, edit and send transfer requests, and reject facilities that are not transfer partners.
  * The requisition-less order endpoints reject orders of any other type.
  * New `POST /api/transfers/send` pushes stock (lots and quantities in packs) to a transfer partner: in one transaction it creates a TRANSFER_PUSH order, ships it with the issue stock event and creates the POD.
  * GET `/api/proofsOfDelivery` accepts a repeatable `type` parameter to filter by order type.
* [OLMIS-8493](https://openlmis.atlassian.net/browse/OLMIS-8493): Transfer orders (TRANSFER_REQUEST, TRANSFER_PUSH) are checked against the new transfer rights instead of the order, shipment and POD rights, which now apply to the other orders only. Requires referencedata with the transfer rights.
  * TRANSFERS_REQUEST at the requesting facility creates, edits, sends and deletes transfer requests and lists the partners to request from; TRANSFERS_SEND at the supplying facility sends stock to a partner, lists the partners to send to, ships and cancels transfers; TRANSFERS_RECEIVE at the receiving facility updates and confirms their PODs.
  * Each of these rights also shows the transfers of its own side; TRANSFERS_VIEW shows a facility's transfers on either side, without changing them.
  * GET `/api/orders`, `/api/orders/numberOfOrdersData` and `/api/proofsOfDelivery` list transfers by the transfer rights and other orders by the existing rights. A transfer POD is listed whatever its program.
  * The order expanded into a shipment, a shipment draft or a POD (`expand=order`, `expand=shipment.order`) carries its `type`, so a client can tell which rights apply.

Bug fixes:
* [OLMIS-8493](https://openlmis.atlassian.net/browse/OLMIS-8493): DELETE `/api/orders` checks the rights for every order's facility, not only for the first order's.
* [OLMIS-8493](https://openlmis.atlassian.net/browse/OLMIS-8493): PUT `/api/shipmentDrafts/{id}` returns 400 when the body names another order than the existing draft's. The rights were checked on the order in the body, and the draft was then moved to that order.
* [OLMIS-8406](https://openlmis.atlassian.net/browse/OLMIS-8406): GET `/api/proofsOfDelivery` now pages identifiers in the database rather than loading every matching row and paging in memory (`HHH000104`). An unsorted search is now ordered by identifier, where before it had no order at all.

9.4.2 / 2026-10-16
==================

Bug fixes:
* [OLMIS-8396](https://openlmis.atlassian.net/browse/OLMIS-8396): A release is published to Maven Central from its own staging repository, so another service's upload cannot fail it or be published with it, and the Central Portal publishes it without a manual step. Only X.Y.Z releases built on master are published; release candidates upload nothing. A Maven publishing failure marks the build unstable and does not stop the Docker image.
* [OLMIS-8405](https://openlmis.atlassian.net/browse/OLMIS-8405): A service whose health check fails stays registered in Consul. Consul no longer removes it after 10 minutes in the critical state. The service registers only once, at startup, so after a removal nginx answered HTTP 502 for it until the container was restarted, even when the service itself had recovered. The health check keeps running and still reports the critical state.

9.4.1 / 2026-10-05
==================

Improvements:
* [OLMIS-8369](https://openlmis.atlassian.net/browse/OLMIS-8369): Order CSV export looks up the facility, processing period and program once per order and fetches products in one batch instead of once per cell.

9.4.0 / 2026-09-28
==================

New functionality added in a backwards-compatible manner:
* [OPSD-45](https://openlmis.atlassian.net/browse/OPSD-45): Allow cancelling an order that cannot be fulfilled instead of confirming a blank shipment.
* [MW-1471](https://openlmis.atlassian.net/browse/MW-1471): Exposed the Prometheus metrics endpoint at `/actuator/prometheus`.

Bug Fixes:
* [OLMIS-8224](https://openlmis.atlassian.net/browse/OLMIS-8224): Jasper report print fixes.
  * A failure of the report service is surfaced. The print endpoints previously answered `200` with an empty body when `POST /api/reports/generate` failed, which reached the user as a blank PDF.
  * Proof of Delivery print - the downloaded file is named proofOfDelivery.pdf (instead of ordersJasperTemplate.pdf).
  * Translated labels wrap instead of being cut off. In French the Order report header rendered `N° de `, `Code de ` and `Statut de la `, fragments that no longer say what the field is; Spanish and Portuguese lost the same three.
  * The Order report header label column was widened into the empty left half of the band. The French, Spanish and Portuguese labels now fit on one line and stay level with their values instead of drifting below them as they wrapped; Spanish and Portuguese no longer break `establecimiento:` / `estabelecimento:` mid-word onto a third line.
  * The Order report no longer lets the injected global header overprint the report title when the header wraps onto a second line.
* [OLMIS-8244](https://openlmis.atlassian.net/browse/OLMIS-8244): Requisition-less orders now store ordered quantity in packs - converted from doses at send time using the orderable's pack rounding configuration (`netContent`, `packRoundingThreshold`, `roundToZero`), matching requisition-based orders. Previously the ordered quantity stayed in doses and was multiplied by net content again during fulfillment (Fulfill view and order PDF), inflating the displayed quantity. Requisition-less orders already sent before this change are intentionally not migrated (their stored value is left as-is).

Improvements:
* [OLMIS-8224](https://openlmis.atlassian.net/browse/OLMIS-8224) Jasper Report translations improvement
* [OLMIS-8280](https://openlmis.atlassian.net/browse/OLMIS-8280) Migrated the SonarCloud analysis to Java 21 by running it through the SonarQube scan action instead of the Gradle plugin, and removed the now-unused Gradle sonar plugin and configuration.
* [OLMIS-8280](https://openlmis.atlassian.net/browse/OLMIS-8280) Removed the axios dependency from the Consul registration script, replacing it with the native Node `http` client (no more axios security advisories to track).
* [OPSD-108](https://openlmis.atlassian.net/browse/OPSD-108) The order print report now shows the order's status in the header.

9.3.2 / 2026-06-09
==================

Improvements:
* [ODRC-24](https://openlmis.atlassian.net/browse/ODRC-24) Global header and translations implemented for reports
New functionality added in a backwards-compatible manner:
* Added extension Flyway migration support - extensions can now ship their own SQL migrations in `db/extension/`, tracked independently in a separate `extension_schema_version` table
* [ODRC-66](https://openlmis.atlassian.net/browse/ODRC-66) Update VVM status validator

Bug Fixes:
* [OE-191](https://openlmis.atlassian.net/browse/OE-191) Manual order retry endpoint (`GET /api/orders/{id}/retry`) now actually re-attempts the FTP transmission and reports the real outcome. The previous implementation merely re-ran `OrderService.save`, which reclassified the order's status based on the current supplying-facility configuration without ever sending the file; an order would flip out of `TRANSFER_FAILED` and the endpoint would report success even though nothing was transmitted to the supplier.

Contract changes:
* [OE-191](https://openlmis.atlassian.net/browse/OE-191) `GET /api/orders/{id}/retry` response semantics:
  * The `result` field in a 200 response now reflects the actual FTP transmission outcome. Orders for which the FTP send fails return `{result: false}` where the previous implementation returned `{result: true}` whenever FTP transfer properties were present, regardless of the real send outcome.
  * Requests targeting an order whose supplying facility has no FTP transfer properties configured (or has only non-FTP transfer properties such as `LocalTransferProperties`) now return HTTP 400 with message key `fulfillment.error.orderRetry.noFtpConfigured`. The previous implementation returned HTTP 200 with `{result: false}` in this case.
  * The order creation flow is unchanged.

9.3.1 / 2026-03-02
==================

Changes: 
* Added `Program code` field to the Order csv 

Improvements:
* Stabilized consul registration and health checks

Bug Fixes:
* Fixed PoD printout for requisition-less orders

9.3.0 / 2025-11-27
==================

Changes:
* Upgrade PostgreSQL JDBC driver to 42.6.2 for PostgreSQL 14 compatibility

9.2.1 / 2025-04-03
==================

Improvements:
* [SELVSUP-43](https://openlmis.atlassian.net/browse/SELVSUP-43): Add Reason Assignment for Stock Event Line Item Creation During Shipment.
  * Introduced a new variable in the `.env` file: `SHIPMENT_REASON_ID`. Default is set to `null`; if provided, the reason will be used during shipment creation.
  * Renamed the existing `TRANSFER_IN_REASON_ID` in the `.env` file, used in Stock Event Line Item Creation During Proof of Delivery to `POD_REASON_ID`. The default reason ID remains unchanged (`e3fc3cf3-da18-44b0-a220-77c985202e06`).

9.2.0 / 2025-03-31
==================

Minor coverage updates and code analysis improvements.

Bug fixes:
* [SELV3-802](https://openlmis.atlassian.net/browse/SELV3-802): Allow user both fulfillment and PoD management

9.1.0 / 2025-02-03
==================

Improvements:
* [OPSD-20](https://openlmis.atlassian.net/browse/OPSD-20): Allow empty shipments and proof of deliveries, new ALLOW_EMPTY_SHIPMENT env variable.

9.0.7 / 2024-10-31
==================

Patch release with performance improvements.

Improvements:
* [SELV3-774](https://openlmis.atlassian.net/browse/SELV3-774): Improved general performance of all create and update
 actions

9.0.6 / 2024-10-31
==================

New functionality added in a backwards-compatible manner:
* [SELV3-705](https://openlmis.atlassian.net/browse/SELV3-705): Add GET `api/orders/numberOfOrdersData` endpoint
* [OAM-17](https://openlmis.atlassian.net/browse/OAM-17): Add Homepage UI alerts
  * GET `/api/requisitions/statusesStatsData` endpoint
    * Number of Requisitions to be created for the month
    * Updates on requisitions (e.g.: approved, rejected, submitted, etc.)
* [OLMIS-7987](https://openlmis.atlassian.net/browse/OLMIS-7987): Incorporate OAM-200. Add DELETE `api/orders` endpoint

Improvements:
* [OLMIS-8002](https://openlmis.atlassian.net/browse/OLMIS-8002): Proof of delivery - improved performance
* [OAM-90](https://openlmis.atlassian.net/browse/OAM-90): Endpoint GET `/api/orders` has now an optional `requisitionless` parameter
* [OIS-14](https://openlmis.atlassian.net/browse/OIS-14): Upgrade Transifex API version
* [OIS-48](https://openlmis.atlassian.net/browse/OIS-48): Update service base images to versions without known vulnerabilities

9.0.5 / 2023-12-12
==================

9.0.4 / 2022-10-07
==================

Improvements:
* [OLMIS-7592](https://openlmis.atlassian.net/browse/OLMIS-7592): Proof of delivery - adding user's signature

9.0.3 / 2022-04-21
==================

Breaking changes:
* [OLMIS-7472](https://openlmis.atlassian.net/browse/OLMIS-7472): Use postgres v12

Improvements:
* [OLMIS-7454](https://openlmis.atlassian.net/browse/OLMIS-7454): Added possibility to create requisition-less order.
* [OLMIS-7517](https://openlmis.atlassian.net/browse/OLMIS-7517): Add unique validation for orderables when updating or sending requisition-less order
* [OLMIS-7508](https://openlmis.atlassian.net/browse/OLMIS-7508): Add validation on product addition table.
* [OLMIS-7568](https://openlmis.atlassian.net/browse/OLMIS-7568): Use openlmis/dev:7 and openlmis/service-base:6.1

Bug fixes:
* [OLMIS-7530](https://openlmis.atlassian.net/browse/OLMIS-7530): Fix retrieving valid sources in  ValidSourceDestinationsStockManagementService.search()

9.0.2 / 2021-10-29
==================

New functionality added in a backwards-compatible manner:
* [OLMIS-7345](https://openlmis.atlassian.net/browse/OLMIS-7345): Updated code due to /validDestinations returns Page<>

Improvements:
* Move FTP transfer and notification logic done after save to extension point, so that the logic can be overridden.

9.0.1 / 2021-07-08
==================

Bug fixes:
* [OLMIS-7336](https://openlmis.atlassian.net/browse/OLMIS-7336): Added javadoc task, fixed docs in Application and ObjReferenceExpander

Improvements:
* Add extension points to post order creation and post shipment creation.

9.0.0 / 2021-05-27
==================

Contract breaking changes:
* [OLMIS-7219](https://openlmis.atlassian.net/browse/OLMIS-7219): Updated POST /orders/batch to return existing orders if already created
  * Clear Hibernate session after order and shipment created
  * Set Hibernate batch insert properties

Improvements:
* [TZUP-169](https://openlmis.atlassian.net/browse/TZUP-169): Made ftp file transfer and email sending configurable on requisition to order
* [TZUP-170](https://openlmis.atlassian.net/browse/TZUP-170): added extradata column to order class

8.2.1 / 2020-12-17
==================

Bug fixes:
* [OLMIS-7169](https://openlmis.atlassian.net/browse/OLMIS-7169): Fixed issue with not closing a connection after generating Jasper reports

8.2.0 / 2020-11-16
=================

New functionality added in a backwards-compatible manner:
* [OLMIS-6782](https://openlmis.atlassian.net/browse/OLMIS-6782): Update Spring Boot version to 2.x:
  * Spring Boot version is 2.2.2.
  * Flyway is at 6.0.8, new mechanism for loading Spring Security for OAuth2 (matching Spring Boot version), new versions for REST Assured, RAML tester, RAML parser, PowerMock, Mockito (so tests will pass) and Java callback mechanism has changed to a general handle() method.
  * Spring application properties for Flyway have changed.
  * Re-implement generation of Jasper reports.
  * Fix repository method signatures (findOne is now findById, etc.); additionally they return Optional.
  * Fix unit tests.
  * Fix integration tests.
  * API definitions require "Keep-Alive" header for web integration tests.

8.1.1 / 2020-04-14
==================

Bug fixes:
* [OLMIS-6776](https://openlmis.atlassian.net/browse/OLMIS-6776): Fixed the issue with invalid token error:
  * A mechanism to retry authentication load after encountering the error was introduced.

8.1.0 / 2019-10-17
==================

New features:
* [OLMIS-6392](https://openlmis.atlassian.net/browse/OLMIS-6392): Added orderable versioning to shipment line items, order line items and proof of delivery line items.
* [OLMIS-6558](https://openlmis.atlassian.net/browse/OLMIS-6558): Add new environment variable - PUBLIC_URL and use to for email generated links

Improvements:
* [OLMIS-4128](https://openlmis.atlassian.net/browse/OLMIS-4128): Change maximum page size to max integer.
* [OLMIS-6129](https://openlmis.atlassian.net/browse/OLMIS-6129): Added package-lock.json file.
* [OLMIS-6374](https://openlmis.atlassian.net/browse/OLMIS-6374): Add new profile for audit logging.
* [OLMIS-6408](https://openlmis.atlassian.net/browse/OLMIS-6408): Added pageable validator.
* [OLMIS-5746](https://openlmis.atlassian.net/browse/OLMIS-5746): Added missing records proofs_of_delivery and shipments to demo data.
* [OLMIS-6494](https://openlmis.atlassian.net/browse/OLMIS-6494): Updated Proof of Delivery report to display the correct version of an orderable.
* [OLMIS-6556](https://openlmis.atlassian.net/browse/OLMIS-6494): Adjust source destination search method to use the programId and facilityId
* [OLMIS-6564](https://openlmis.atlassian.net/browse/OLMIS-6564): Changed wiremock dependency configuration to avoid issue with HTTP response compression.

Bug fixes:
* [OLMIS-6479](https://openlmis.atlassian.net/browse/OLMIS-6479): Searching for PoD by Order ID now works properly even if PoD has no line items.

8.0.2 / 2019-05-27
==================

Bug fixes and improvements:
* [OLMIS-5832](https://openlmis.atlassian.net/browse/OLMIS-5832): Validate shipment file templates for expected presence of required columns.
* [OLMIS-5833](https://openlmis.atlassian.net/browse/OLMIS-5833): Support parsing shipment files when shipment template is configured to use product code or orderable id column. Improve line item validations.
* [OLMIS-5834](https://openlmis.atlassian.net/browse/OLMIS-5834): Support parsing shipment files when shipment template is configured to use order code field.
* [OLMIS-5912](https://openlmis.atlassian.net/browse/OLMIS-5912): Fixed issue with converting requisition to order when status message was too long.
* [OLMIS-5912](https://openlmis.atlassian.net/browse/OLMIS-3496): Fixed performance issues with GET /api/proofsOfDelivery endpoint.
* [OLMIS-3773](https://openlmis.atlassian.net/browse/OLMIS-3773): Adjusted facility search by ids after changing return type to page.
* [OLMIS-5672](https://openlmis.atlassian.net/browse/OLMIS-5672): Accept changes to transfer properties to monitor shipment ftp servers.
* [OLMIS-5671](https://openlmis.atlassian.net/browse/OLMIS-5671): Shipment file processing supports local file path as well as SFTP servers.
* [OLMIS-5675](https://openlmis.atlassian.net/browse/OLMIS-5675): Capture shipment line items with unresolved orderable in extra data. File processing succeeds with unresolved orderable.
* [OLMIS-5985](https://openlmis.atlassian.net/browse/OLMIS-5985): Archived shipment files are prefixed with date/time to avoid filename collision.
* [OLMIS-5986](https://openlmis.atlassian.net/browse/OLMIS-5986): For shipment files that did not process successfully, write an error log file in the errors folder that describes why it failed to process. 
* [OLMIS-4531](https://openlmis.atlassian.net/browse/OLMIS-4531): Added compressing HTTP POST responses.

8.0.0 / 2018-12-12
==================

Contract breaking changes:
* [OLMIS-5479](https://openlmis.atlassian.net/browse/OLMIS-5479): Refactored /api/orderFileTemplate API into /api/fileTemplate that persists config for both order and shipment templates.
* [OLMIS-5480](https://openlmis.atlassian.net/browse/OLMIS-5480): Updated Transfer properties so that it can also be used to persist transfer properties for shipment files imports.


Bug fixes and improvements added in a backwards-compatible manner:
* [OLMIS-4442](https://openlmis.atlassian.net/browse/OLMIS-4442): Fixed problem with changing transfer properties type.
  * Added user friendly message for facility duplication in transfer properties.
* [OLMIS-4295](https://openlmis.atlassian.net/browse/OLMIS-4295): Updated checkstyle to use newest google style.
* [OLMIS-3078](https://openlmis.atlassian.net/browse/OLMIS-3078): Made Javers log initializer not iterate over all items, only those without logs.
* [OLMIS-4942](https://openlmis.atlassian.net/browse/OLMIS-4942): Added currency, number and date settings to application properties.
* [OLMIS-4943](https://openlmis.atlassian.net/browse/OLMIS-4943): Fixed Jasper reports to use service locale settings.
* [OLMIS-5668](https://openlmis.atlassian.net/browse/OLMIS-5668): Removed loginRestricted from the UserDto class.
* [OLMIS-5670](https://openlmis.atlassian.net/browse/OLMIS-5670): Added spring integration code to configure message channels to poll ftp servers for shipment files.
* [OLMIS-5473](https://openlmis.atlassian.net/browse/OLMIS-5673): Parse, create and persist shipment objects from csv files 
* [OLMIS-5674](https://openlmis.atlassian.net/browse/OLMIS-5674): Add extraData column on shipment Line Item. Persist any extra column defined in shipment file template.

7.0.1 / 2018-08-16
==================

Improvements:
* [OLMIS-4646](https://openlmis.atlassian.net/browse/OLMIS-4646): Added Jenkinsfile
* [OLMIS-2923](https://openlmis.atlassian.net/browse/OLMIS-2923): Updated demo data loading approach
* [OLMIS-4354](https://openlmis.atlassian.net/browse/OLMIS-4354): Improved POST /api/shipments endpoint
  * Reduced number of calls to the stock management service
* [OLMIS-4293](https://openlmis.atlassian.net/browse/OLMIS-4293): Improved performance of get orders
* [OLMIS-4905](https://openlmis.atlassian.net/browse/OLMIS-4905): Updated notification service to use v2 endpoint.
* [OLMIS-4491](https://openlmis.atlassian.net/browse/OLMIS-4491): Added new demo data loading strategy.
* [OLMIS-4820](https://openlmis.atlassian.net/browse/OLMIS-4820): Updated BasicOrderDtoBuilder to fetch programs and periods in bulk.

7.0.0 / 2018-04-24
==================

Contract breaking changes:
* [OLMIS-3613](https://openlmis.atlassian.net/browse/OLMIS-3613): Removed approved quantity from Order Line Item
* [OLMIS-3956](https://openlmis.atlassian.net/browse/OLMIS-3956): Modified Proof Of Delivery model
  * Proof Of Delivery is related with shipment, not order
  * Proof Of Delivery and related line items have new fields
  * For external orders the service will create related shipment and Proof Of Delivery
  * Database migration will handle a new structure for legacy data
  * The submit endpoint has been merged with the update endpoint
  * The GET all POD endpoint will filter out those PODs to which user has no right.
* [OLMIS-3958](https://openlmis.atlassian.net/browse/OLMIS-3958): Ordered Quantity value is now in packs. Filled Quantity and Packs To Ship have been removed.
* [OLMIS-4165](https://openlmis.atlassian.net/browse/OLMIS-4165): Changed Order search endpoint and renamed its parameters, added database pagination and introduced permission strings.
* [OLMIS-4119](https://openlmis.atlassian.net/browse/OLMIS-4119): Change POD endpoint name to proofsOfDelivery.
* [OLMIS-4001](https://openlmis.atlassian.net/browse/OLMIS-4001): Made it possible to print Proof of Delivery. Removed the obsolete "/proofOfDeliveryTemplates" endpoint.

New features:
* [OLMIS-3663](https://openlmis.atlassian.net/browse/OLMIS-3663): Created Shipment resource model
* [OLMIS-1611](https://openlmis.atlassian.net/browse/OLMIS-1611): Send stock event when shipment is finalized
* [OLMIS-3881](https://openlmis.atlassian.net/browse/OLMIS-3881): Create Proof Of Delivery draft for finalized shipment
* [OLMIS-235](https://openlmis.atlassian.net/browse/OLMIS-235): Send Stock Event on Proof of Delivery confirmation
* [OLMIS-3991](https://openlmis.atlassian.net/browse/OLMIS-3991): Confirming Proof of Delivery will now result in sending a notification to the user that created the shipment
* [OLMIS-3994](https://openlmis.atlassian.net/browse/OLMIS-3994): Added audit logging for ProofOfDelivery
  * We are able to track:
    * Any changes to PoD line items
    * Any changes to receivedBy, deliveredBy, receivedDate fields
    * Confirmation of the PoD (changing status to confirmed)
  * The audit include changes made, date and user making changes.
  * The audit logs for any given PoD can be retrieve by related endpoint
* [OLMIS-4266](https://openlmis.atlassian.net/browse/OLMIS-4266): Provided expand pattern for shipments and PoDs
* [OLMIS-4262](https://openlmis.atlassian.net/browse/OLMIS-4262): Added orderId parameter to GET /proofsOfDelivery

Bug fixes and improvements added in a backwards-compatible manner:
* [OLMIS-3607](https://openlmis.atlassian.net/browse/OLMIS-3607): Added update details to Order
* [OLMIS-3608](https://openlmis.atlassian.net/browse/OLMIS-3608): Added possibility to extend last updater object in Order
* [OLMIS-3135](https://openlmis.atlassian.net/browse/OLMIS-3135): Handle API Key requests.
  * For now all requests are blocked.
* [OLMIS-3778](https://openlmis.atlassian.net/browse/OLMIS-3778): Fixed service checks the rights of a wrong user
* [OLMIS-3955](https://openlmis.atlassian.net/browse/OLMIS-3955): Renamed PICKING order status to FULFILLING. Removed PICKED and IN_TRANSIT.
* [OLMIS-3954](https://openlmis.atlassian.net/browse/OLMIS-3954): Updated order status to FULFILLING when creating shipment draft and ORDERED when deleting.
* [OLMIS-3952](https://openlmis.atlassian.net/browse/OLMIS-3952): Created order status is set to ORDERED based on supplying facility program fulfilling setting.
* [OLMIS-3826](https://openlmis.atlassian.net/browse/OLMIS-3826): Requesting facilities endpoint now accepts multiple supplyingFacilityId parameters.
* [OLMIS-4168](https://openlmis.atlassian.net/browse/OLMIS-4168): Made sure that PoD endpoints will use new rights
* [OLMIS-4240](https://openlmis.atlassian.net/browse/OLMIS-4240): Updated orders endpoint to respect user rights
* [OLMIS-4078](https://openlmis.atlassian.net/browse/OLMIS-4078): Removed line item validation from shipment draft to allow starting order fulfillment even if no matching stock cards.
* [OLMIS-4216](https://openlmis.atlassian.net/browse/OLMIS-4216): Fixed problem with saving an order if supplying facility does not support a program
* [OLMIS-4281](https://openlmis.atlassian.net/browse/OLMIS-4281): Updated Orderable service to use new reference data API
* [OLMIS-4500](https://openlmis.atlassian.net/browse/OLMIS-4500): Split huge requests to other services into smaller chunks
* [OLMIS-4452](https://openlmis.atlassian.net/browse/OLMIS-4452): Fixed filtering Orders by Processing Period start/end date:
  * Now if any day from period matches filter interval it will be returned.
  * Fixed issues with result pagination.

6.1.0 / 2017-11-09
==================

New functionality added in a backwards-compatible manner:
* [OLMIS-3221](https://openlmis.atlassian.net/browse/OLMIS-3221): Added period start and end dates parameters to the order search endpoint

Improvements added in a backwards-compatible manner:
* [OLMIS-3112](https://openlmis.atlassian.net/browse/OLMIS-3206): Added OrderNumberGenerator extension point. Changed the default implementation to provide 8 character, base36 order numbers.

6.0.0 / 2017-09-01
==================

Contract breaking changes:
* [OLMIS-2898](https://openlmis.atlassian.net/browse/OLMIS-2898): Changed POD receivedDate from ZonedDateTime to LocalDate.

New functionality added in a backwards-compatible manner:
* [OLMIS-2724](https://openlmis.atlassian.net/browse/OLMIS-2724): Added an endpoint for retrieving all the available, distinct requesting facilities.
* [OLMIS-2851](https://openlmis.atlassian.net/browse/OLMIS-2851): Let external applications (that run in a browser) access our APIs
  * Add CORS support.

Bug fixes and improvements (backwards-compatible):
* [OLMIS-2871](https://openlmis.atlassian.net/browse/OLMIS-2871): The service now uses an Authorization header instead of an access_token request parameter when communicating with other services.
* [OLMIS-3059](https://openlmis.atlassian.net/browse/OLMIS-3059): The search orders endpoint now sorts the orders by created date property (most recent first).
* [OLMIS-3045](https://openlmis.atlassian.net/browse/OLMIS-3045): Fix Single Order Report
  * Display the approvedQuantity rather than orderedQuantity. Note that OrderController loads this JRXML file directly from disk. It is therefore unnecessary to insert a compiled version of it into the database via a migration script.


5.0.0 / 2017-07-20
==================

Contract breaking changes:
* [OLMIS-2612](https://openlmis.atlassian.net/browse/OLMIS-2612): Configuration settings endpoints
(/api/configurationSettings) are no longer available. Use environment variables to configure the application.

Bug fixes and improvements (backwards-compatible):
* [OLMIS-2795](https://openlmis.atlassian.net/browse/OLMIS-2795): Added missing REJECTED status to the fulfillment domain.
* [OLMIS-2850](https://openlmis.atlassian.net/browse/OLMIS-2850): Fix to generateMigration being run too often.

4.0.0 / 2017-06-23
==================

New functionality added in a backwards-compatible manner:
* [OLMIS-2551](https://openlmis.atlassian.net/browse/OLMIS-2551): Added an endpoint for batch
order creation, which allows creating multiple orders in one transaction
* Added pricePerPack to ProgramOrderableDto
* [OLMIS-2611](https://openlmis.atlassian.net/browse/OLMIS-2611): Added using locale from env file

Performance improvements added in a backwards-compatible manner:
* Removed Products with Zero-Quantity Values from Order Export File
* Set *LAZY* flag for all collections inside Order and Proof of Delivery classes
* A single request with orderable IDs will be sent to reference-data service when Order Dto object
is created
* Improve performance of view right checking for multiple orders
* Search endpoint performance fixes:
  * Create basic order dto object only for orders that would be returned.
  * Moved sort command into database layer.

Contract breaking changes:
* Order endpoints (except for *POST /orders* and *GET /orders/{id}*) will now return new, smaller
Dto object, which only contains basic information about the order.

3.0.3 / 2017-05-26
==================

Bug fixes and improvements (backwards-compatible):

* [OLMIS-1696](https://openlmis.atlassian.net/browse/OLMIS-1696): removed redundant fields
from ProgramOrderableDto
  * Adjusted report to changes in referencedata database.
* [OLMIS-2484](https://openlmis.atlassian.net/browse/OLMIS-2484): added FTP properties demo-data
for Balaka District Warehouse

3.0.2 / 2017-05-08
==================
Dev and tooling updates made in a backwards-compatible manner:

* [OLMIS-1972](https://openlmis.atlassian.net/browse/OLMIS-1972): Update Postgres from 9.4 to 9.6
  * This upgrade will apply automatically and all data will migrate.
* Update [Docker Dev Image](https://github.com/OpenLMIS/docker-dev) for builds from v1 to v2
  * Moves the sync_transifex.sh script out of each service and into the Docker Dev Image.
* [OLMIS-2155](https://openlmis.atlassian.net/browse/OLMIS-2155): Use the date converter from
Hibernate for Java 8 in order to improve persistence performance

3.0.1 / 2017-03-29
==================

Bug fixes, security and performance improvements (backwards-compatible):

* [OLMIS-1395](https://openlmis.atlassian.net/browse/OLMIS-1395): Print Order PDF
  * Improve the formatting of the PDF when printing an order.
* [OLMIS-1428](https://openlmis.atlassian.net/browse/OLMIS-1428): Forbid creating new order file
template
  * Only one order file template can exist in the system. If an order file template already
  exists, update it.
* [OLMIS-1453](https://openlmis.atlassian.net/browse/OLMIS-1453): Improve validation for transfer
 properties
  * This includes ftp and local transfer properties.
* [OLMIS-2002](https://openlmis.atlassian.net/browse/OLMIS-2002): Improve error handling for
printing a POD
* [OLMIS-2003](https://openlmis.atlassian.net/browse/OLMIS-2003): Forbid updating a POD after it
is submitted (confirmed)
* [OLMIS-2044](https://openlmis.atlassian.net/browse/OLMIS-2044): Fix print POD
* [OLMIS-2117](https://openlmis.atlassian.net/browse/OLMIS-2117): Improve error message for POD
template for printing
* [OLMIS-7225](https://openlmis.atlassian.net/browse/OLMIS-7225): Add extension point for new OrderCode

3.0.0 / 2017-03-01
==================

* Released openlmis-fulfillment 3.0.0 as part of openlmis-ref-distro 3.0.0. See [3.0.0 Release
Notes](https://openlmis.atlassian.net/wiki/display/OP/3.0.0+Release+Notes).
  * This was the first stable release of openlmis-fulfillment. It builds on the code, patterns,
  and lessons learned from OpenLMIS 1 and 2.
