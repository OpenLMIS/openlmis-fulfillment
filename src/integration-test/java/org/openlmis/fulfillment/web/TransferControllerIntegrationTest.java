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

package org.openlmis.fulfillment.web;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.junit.Assert.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.openlmis.fulfillment.i18n.MessageKeys.PERMISSION_MISSING;
import static org.openlmis.fulfillment.i18n.MessageKeys.TRANSFER_DUPLICATE_LINE_ITEM;
import static org.openlmis.fulfillment.i18n.MessageKeys.TRANSFER_INVALID_PAIR;
import static org.openlmis.fulfillment.i18n.MessageKeys.TRANSFER_INVALID_QUANTITY;
import static org.openlmis.fulfillment.i18n.MessageKeys.TRANSFER_NOTHING_TO_SEND;
import static org.openlmis.fulfillment.i18n.MessageKeys.TRANSFER_NOT_TRANSFER_REQUEST;
import static org.openlmis.fulfillment.i18n.MessageKeys.TRANSFER_ORDERABLE_NOT_FOUND;
import static org.openlmis.fulfillment.i18n.MessageKeys.TRANSFER_QUANTITY_TOO_LARGE;
import static org.openlmis.fulfillment.i18n.MessageKeys.TRANSFER_REQUIRED_FIELD;
import static org.openlmis.fulfillment.service.PermissionService.ORDER_CREATE;
import static org.openlmis.fulfillment.service.PermissionService.SHIPMENTS_EDIT;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

import guru.nidi.ramltester.junit.RamlMatchers;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.openlmis.fulfillment.OrderDataBuilder;
import org.openlmis.fulfillment.domain.Order;
import org.openlmis.fulfillment.domain.OrderStatus;
import org.openlmis.fulfillment.domain.OrderType;
import org.openlmis.fulfillment.domain.VersionEntityReference;
import org.openlmis.fulfillment.repository.OrderRepository;
import org.openlmis.fulfillment.service.ExternalApiException;
import org.openlmis.fulfillment.service.OrderService;
import org.openlmis.fulfillment.service.PermissionService;
import org.openlmis.fulfillment.service.referencedata.FacilityDto;
import org.openlmis.fulfillment.service.referencedata.FacilityReferenceDataService;
import org.openlmis.fulfillment.service.referencedata.OrderableReferenceDataService;
import org.openlmis.fulfillment.service.referencedata.ProgramDto;
import org.openlmis.fulfillment.service.referencedata.ProgramReferenceDataService;
import org.openlmis.fulfillment.service.referencedata.UserDto;
import org.openlmis.fulfillment.service.transfer.TransferDirection;
import org.openlmis.fulfillment.service.transfer.TransferPartnerService;
import org.openlmis.fulfillment.service.transfer.TransferSendService;
import org.openlmis.fulfillment.testutils.FacilityDataBuilder;
import org.openlmis.fulfillment.testutils.OrderableDataBuilder;
import org.openlmis.fulfillment.testutils.ProgramDataBuilder;
import org.openlmis.fulfillment.testutils.UserDataBuilder;
import org.openlmis.fulfillment.util.AuthenticationHelper;
import org.openlmis.fulfillment.web.util.LocalizedMessageDto;
import org.openlmis.fulfillment.web.util.OrderDto;
import org.openlmis.fulfillment.web.util.OrderLineItemDto;
import org.openlmis.fulfillment.web.util.TransferSendDto;
import org.openlmis.fulfillment.web.util.UserObjectReferenceDto;
import org.openlmis.fulfillment.web.util.VersionIdentityDto;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;

@SuppressWarnings("PMD.TooManyMethods")
public class TransferControllerIntegrationTest extends BaseWebIntegrationTest {

  private static final String PARTNERS_URL = "/api/transfers/partners";
  private static final String REQUESTS_URL = "/api/transfers/requests";
  private static final String REQUEST_URL = REQUESTS_URL + "/{id}";
  private static final String SEND_URL = REQUEST_URL + "/send";
  private static final String TRANSFER_SEND_URL = "/api/transfers/send";

  private static final String FACILITY_ID_PARAM = "facilityId";
  private static final String PROGRAM_ID_PARAM = "programId";
  private static final String DIRECTION_PARAM = "direction";

  @MockBean
  private TransferPartnerService transferPartnerService;

  @MockBean
  private TransferSendService transferSendService;

  @MockBean
  private PermissionService permissionService;

  @MockBean
  private OrderService orderService;

  @MockBean
  private OrderRepository orderRepository;

  @MockBean
  private AuthenticationHelper authenticationHelper;

  @MockBean
  private FacilityReferenceDataService facilityService;

  @MockBean
  private ProgramReferenceDataService programService;

  @MockBean
  private OrderableReferenceDataService orderableService;

  private final UserDto user = new UserDataBuilder().withId(INITIAL_USER_ID).build();

  private FacilityDto requesting;
  private FacilityDto supplying;
  private ProgramDto program;
  private Order transferRequest;
  private OrderDto transferRequestDto;

  @Before
  public void setUp() {
    when(authenticationHelper.getCurrentUser()).thenReturn(user);

    program = new ProgramDataBuilder().build();
    requesting = new FacilityDataBuilder().withName("Requesting")
        .withSupportedPrograms(Collections.singletonList(program)).build();
    supplying = new FacilityDataBuilder().withName("Supplying")
        .withSupportedPrograms(Collections.singletonList(program)).build();

    when(facilityService.findOne(requesting.getId())).thenReturn(requesting);
    when(facilityService.findOne(supplying.getId())).thenReturn(supplying);
    when(facilityService.findByIds(anySet())).thenReturn(Arrays.asList(requesting, supplying));
    when(programService.findOne(program.getId())).thenReturn(program);
    // every requested orderable exists, with 10 doses per pack
    when(orderableService.findByIdentities(anySet())).thenAnswer(invocation -> {
      Set<VersionEntityReference> identities = invocation.getArgument(0);
      return identities.stream()
          .map(identity -> new OrderableDataBuilder()
              .withId(identity.getId())
              .withVersionNumber(identity.getVersionNumber())
              .withNetContent(10)
              .build())
          .collect(Collectors.toList());
    });

    transferRequest = new OrderDataBuilder()
        .withType(OrderType.TRANSFER_REQUEST)
        .withExternalId(null)
        .withStatus(OrderStatus.CREATING)
        .withQuotedCost(BigDecimal.ZERO)
        .withProcessingPeriodId(null)
        .withProgramId(program.getId())
        .withFacilityId(requesting.getId())
        .withRequestingFacilityId(requesting.getId())
        .withReceivingFacilityId(requesting.getId())
        .withSupplyingFacilityId(supplying.getId())
        .withCreatedById(INITIAL_USER_ID)
        .withoutLineItems()
        .build();
    transferRequestDto = OrderDto.newInstance(transferRequest, exporter);

    given(orderRepository.findById(transferRequest.getId()))
        .willReturn(Optional.of(transferRequest));
    given(transferPartnerService
        .isValidPair(supplying.getId(), requesting.getId(), program.getId()))
        .willReturn(true);
  }

  @Test
  public void shouldReturnTransferPartners() {
    given(transferPartnerService
        .getPartners(requesting.getId(), program.getId(), TransferDirection.REQUEST))
        .willReturn(Collections.singletonList(supplying));

    FacilityDto[] response = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam(FACILITY_ID_PARAM, requesting.getId())
        .queryParam(PROGRAM_ID_PARAM, program.getId())
        .queryParam(DIRECTION_PARAM, TransferDirection.REQUEST)
        .when()
        .get(PARTNERS_URL)
        .then()
        .statusCode(200)
        .extract().as(FacilityDto[].class);

    assertThat(response.length, is(1));
    assertThat(response[0].getId(), is(supplying.getId()));
    verify(permissionService)
        .canViewTransferPartners(requesting.getId(), TransferDirection.REQUEST);
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectTransferPartnersWhenUserHasNoRight() {
    doThrow(new MissingPermissionException(ORDER_CREATE))
        .when(permissionService)
        .canViewTransferPartners(requesting.getId(), TransferDirection.REQUEST);

    String messageKey = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam(FACILITY_ID_PARAM, requesting.getId())
        .queryParam(PROGRAM_ID_PARAM, program.getId())
        .queryParam(DIRECTION_PARAM, TransferDirection.REQUEST)
        .when()
        .get(PARTNERS_URL)
        .then()
        .statusCode(403)
        .extract().path(MESSAGE_KEY);

    assertThat(messageKey, is(equalTo(PERMISSION_MISSING)));
    verify(transferPartnerService, never()).getPartners(any(), any(), any());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectTransferPartnersWithUnknownDirection() {
    restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam(FACILITY_ID_PARAM, requesting.getId())
        .queryParam(PROGRAM_ID_PARAM, program.getId())
        .queryParam(DIRECTION_PARAM, "SIDEWAYS")
        .when()
        .get(PARTNERS_URL)
        .then()
        .statusCode(400);

    verify(transferPartnerService, never()).getPartners(any(), any(), any());
  }

  @Test
  public void shouldCreateTransferRequest() {
    given(orderService.createTransferRequest(any(OrderDto.class), eq(user.getId())))
        .willReturn(transferRequest);
    // the receiving facility is always the requesting one, whatever the client sends
    transferRequestDto.setReceivingFacility(supplying);
    transferRequestDto.setFacility(supplying);
    transferRequestDto.setQuotedCost(BigDecimal.TEN);
    transferRequestDto.setEmergency(true);
    // the creator is always the caller, whatever the client sends
    transferRequestDto.setCreatedBy(new UserDataBuilder().build());

    String type = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .body(transferRequestDto)
        .when()
        .post(REQUESTS_URL)
        .then()
        .statusCode(201)
        .extract().path("type");

    assertThat(type, is(OrderType.TRANSFER_REQUEST.name()));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());

    verify(permissionService).canCreateTransferRequest(requesting.getId());
    verify(transferPartnerService)
        .isValidPair(supplying.getId(), requesting.getId(), program.getId());

    ArgumentCaptor<OrderDto> captor = ArgumentCaptor.forClass(OrderDto.class);
    verify(orderService).createTransferRequest(captor.capture(), eq(user.getId()));
    OrderDto created = captor.getValue();
    assertThat(created.getId(), is((UUID) null));
    assertThat(created.getExternalId(), is((UUID) null));
    assertThat(created.getReceivingFacility().getId(), is(requesting.getId()));
    assertThat(created.getFacility().getId(), is(requesting.getId()));
    assertThat(created.getQuotedCost(), is(BigDecimal.ZERO));
    assertThat(created.getEmergency(), is(Boolean.FALSE));
    assertThat(created.getCreatedBy().getId(), is(user.getId()));
  }

  @Test
  public void shouldRejectTransferRequestForInvalidPair() {
    given(transferPartnerService
        .isValidPair(supplying.getId(), requesting.getId(), program.getId()))
        .willReturn(false);

    String messageKey = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .body(transferRequestDto)
        .when()
        .post(REQUESTS_URL)
        .then()
        .statusCode(400)
        .extract().path(MESSAGE_KEY);

    assertThat(messageKey, is(TRANSFER_INVALID_PAIR));
    verify(orderService, never()).createTransferRequest(any(), any());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectTransferRequestWithoutSupplyingFacility() {
    transferRequestDto.setSupplyingFacility(null);

    String messageKey = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .body(transferRequestDto)
        .when()
        .post(REQUESTS_URL)
        .then()
        .statusCode(400)
        .extract().path(MESSAGE_KEY);

    assertThat(messageKey, is(TRANSFER_REQUIRED_FIELD));
    verify(orderService, never()).createTransferRequest(any(), any());
    // the request itself breaks the RAML schema on purpose, so no RAML assertion here
  }

  @Test
  public void shouldRejectTransferRequestWhenUserHasNoRight() {
    doThrow(new MissingPermissionException(ORDER_CREATE))
        .when(permissionService).canCreateTransferRequest(requesting.getId());

    restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .body(transferRequestDto)
        .when()
        .post(REQUESTS_URL)
        .then()
        .statusCode(403);

    verify(transferPartnerService, never()).isValidPair(any(), any(), any());
    verify(orderService, never()).createTransferRequest(any(), any());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldUpdateTransferRequest() {
    given(orderService.updateOrder(eq(transferRequest.getId()), any(OrderDto.class),
        eq(user.getId()))).willReturn(transferRequest);

    restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(REQUEST_URL)
        .then()
        .statusCode(200);

    verify(permissionService).canCreateTransferRequest(requesting.getId());
    verify(transferPartnerService)
        .isValidPair(supplying.getId(), requesting.getId(), program.getId());
    verify(orderService)
        .updateOrder(eq(transferRequest.getId()), any(OrderDto.class), eq(user.getId()));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldCheckRightAndPairOnSavedTransferRequestWhenUpdating() {
    givenBodyWithOtherFacilities();
    given(orderService.updateOrder(eq(transferRequest.getId()), any(OrderDto.class),
        eq(user.getId()))).willReturn(transferRequest);

    restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(REQUEST_URL)
        .then()
        .statusCode(200);

    verifyCheckedOnSavedTransferRequest();
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectTransferRequestUpdateWhenUserHasNoRight() {
    givenBodyWithOtherFacilities();
    doThrow(new MissingPermissionException(ORDER_CREATE))
        .when(permissionService).canCreateTransferRequest(requesting.getId());

    String messageKey = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(REQUEST_URL)
        .then()
        .statusCode(403)
        .extract().path(MESSAGE_KEY);

    assertThat(messageKey, is(equalTo(PERMISSION_MISSING)));
    verify(transferPartnerService, never()).isValidPair(any(), any(), any());
    verify(orderService, never()).updateOrder(any(), any(), any());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldNotUpdateOrderThatIsNotTransferRequest() {
    transferRequest.setType(OrderType.REQUISITION_LESS);

    String messageKey = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(REQUEST_URL)
        .then()
        .statusCode(400)
        .extract().path(MESSAGE_KEY);

    assertThat(messageKey, is(TRANSFER_NOT_TRANSFER_REQUEST));
    verify(orderService, never()).updateOrder(any(), any(), any());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldNotUpdateTransferRequestWhenPairIsNoLongerValid() {
    given(transferPartnerService
        .isValidPair(supplying.getId(), requesting.getId(), program.getId()))
        .willReturn(false);

    String messageKey = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(REQUEST_URL)
        .then()
        .statusCode(400)
        .extract().path(MESSAGE_KEY);

    assertThat(messageKey, is(TRANSFER_INVALID_PAIR));
    verify(orderService, never()).updateOrder(any(), any(), any());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldReturnNotFoundWhenTransferRequestDoesNotExist() {
    UUID missingId = UUID.randomUUID();
    given(orderRepository.findById(missingId)).willReturn(Optional.empty());

    restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, missingId)
        .body(transferRequestDto)
        .when()
        .put(REQUEST_URL)
        .then()
        .statusCode(404);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldSendTransferRequest() {
    transferRequestDto.setOrderLineItems(Collections.singletonList(lineItem(10L)));
    given(orderService.updateOrder(eq(transferRequest.getId()), any(OrderDto.class),
        eq(user.getId()))).willReturn(transferRequest);

    restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(SEND_URL)
        .then()
        .statusCode(200);

    verify(orderService).convertOrderedQuantitiesToPacks(transferRequest);
    ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
    verify(orderRepository).save(captor.capture());
    assertThat(captor.getValue().getStatus(), is(OrderStatus.ORDERED));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldCheckRightAndPairOnSavedTransferRequestWhenSending() {
    givenBodyWithOtherFacilities();
    transferRequestDto.setOrderLineItems(Collections.singletonList(lineItem(10L)));
    given(orderService.updateOrder(eq(transferRequest.getId()), any(OrderDto.class),
        eq(user.getId()))).willReturn(transferRequest);

    restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(SEND_URL)
        .then()
        .statusCode(200);

    verifyCheckedOnSavedTransferRequest();
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectTransferRequestSendWhenUserHasNoRight() {
    transferRequestDto.setOrderLineItems(Collections.singletonList(lineItem(10L)));
    givenBodyWithOtherFacilities();
    doThrow(new MissingPermissionException(ORDER_CREATE))
        .when(permissionService).canCreateTransferRequest(requesting.getId());

    String messageKey = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(SEND_URL)
        .then()
        .statusCode(403)
        .extract().path(MESSAGE_KEY);

    assertThat(messageKey, is(equalTo(PERMISSION_MISSING)));
    verify(transferPartnerService, never()).isValidPair(any(), any(), any());
    verify(orderService, never()).updateOrder(any(), any(), any());
    verify(orderRepository, never()).save(any(Order.class));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldNotSendTransferRequestWhenPairIsNoLongerValid() {
    given(transferPartnerService
        .isValidPair(supplying.getId(), requesting.getId(), program.getId()))
        .willReturn(false);

    restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(SEND_URL)
        .then()
        .statusCode(400);

    verify(orderRepository, never()).save(any(Order.class));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldNotSendTransferRequestWithoutLineItems() {
    String messageKey = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(SEND_URL)
        .then()
        .statusCode(400)
        .extract().path(MESSAGE_KEY);

    assertThat(messageKey, is(TRANSFER_NOTHING_TO_SEND));
    verify(orderService, never()).updateOrder(any(), any(), any());
    verify(orderRepository, never()).save(any(Order.class));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldNotSendTransferRequestWhenAllQuantitiesAreZero() {
    transferRequestDto.setOrderLineItems(Arrays.asList(lineItem(0L), lineItem(0L)));

    String messageKey = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(SEND_URL)
        .then()
        .statusCode(400)
        .extract().path(MESSAGE_KEY);

    assertThat(messageKey, is(TRANSFER_NOTHING_TO_SEND));
    verify(orderRepository, never()).save(any(Order.class));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldUpdateTransferRequestWithoutLineItems() {
    // saving a draft with no products is fine, only sending it is not
    given(orderService.updateOrder(eq(transferRequest.getId()), any(OrderDto.class),
        eq(user.getId()))).willReturn(transferRequest);

    restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .pathParam(ID, transferRequest.getId())
        .body(transferRequestDto)
        .when()
        .put(REQUEST_URL)
        .then()
        .statusCode(200);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  // POST /api/transfers/send

  @Test
  public void shouldSendTransfer() {
    Order pushed = pushedOrder();
    TransferSendDto transfer = transferSend(5L);
    given(transferSendService.send(any(TransferSendDto.class), eq(user.getId())))
        .willReturn(pushed);

    OrderDto response = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .body(transfer)
        .when()
        .post(TRANSFER_SEND_URL)
        .then()
        .statusCode(201)
        .extract().as(OrderDto.class);

    assertThat(response.getType(), is(OrderType.TRANSFER_PUSH));
    assertThat(response.getStatus(), is(OrderStatus.SHIPPED));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());

    verify(permissionService).canSendTransfer(supplying.getId());
    verify(transferPartnerService)
        .isValidPair(supplying.getId(), requesting.getId(), program.getId());

    ArgumentCaptor<TransferSendDto> captor = ArgumentCaptor.forClass(TransferSendDto.class);
    verify(transferSendService).send(captor.capture(), eq(user.getId()));
    assertThat(captor.getValue().getLineItems().get(0).getQuantity(), is(5L));
    assertThat(captor.getValue().getLineItems().get(0).getLotId(),
        is(transfer.getLineItems().get(0).getLotId()));
  }

  @Test
  public void shouldNotSendTransferWhenUserHasNoShipmentsEditRight() {
    doThrow(new MissingPermissionException(SHIPMENTS_EDIT))
        .when(permissionService).canSendTransfer(supplying.getId());

    String messageKey = postTransferSend(transferSend(5L), 403);

    assertThat(messageKey, is(PERMISSION_MISSING));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldNotSendTransferForInvalidPair() {
    given(transferPartnerService
        .isValidPair(supplying.getId(), requesting.getId(), program.getId()))
        .willReturn(false);

    String messageKey = postTransferSend(transferSend(5L), 400);

    assertThat(messageKey, is(TRANSFER_INVALID_PAIR));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldNotSendTransferWithoutReceivingFacility() {
    TransferSendDto transfer = transferSend(5L);
    transfer.setReceivingFacilityId(null);

    // the request breaks the RAML schema on purpose, so it is not checked against it
    String messageKey = postTransferSend(transfer, 400, false);

    assertThat(messageKey, is(TRANSFER_REQUIRED_FIELD));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldSendTransferAsShippedByUserForServiceToken() {
    when(authenticationHelper.getCurrentUser()).thenReturn(null);
    UUID shippedById = UUID.randomUUID();
    TransferSendDto transfer = transferSend(5L);
    transfer.setShippedBy(UserObjectReferenceDto.create(shippedById, BASE_URL));
    given(transferSendService.send(any(TransferSendDto.class), eq(shippedById)))
        .willReturn(new OrderDataBuilder()
            .withType(OrderType.TRANSFER_PUSH)
            .withProgramId(program.getId())
            .withSupplyingFacilityId(supplying.getId())
            .withFacilityId(requesting.getId())
            .withRequestingFacilityId(requesting.getId())
            .withReceivingFacilityId(requesting.getId())
            .withoutLineItems()
            .build());

    postTransferSend(transfer, 201);

    verify(transferSendService).send(any(TransferSendDto.class), eq(shippedById));
  }

  @Test
  public void shouldNotSendTransferForServiceTokenWithoutShippedBy() {
    when(authenticationHelper.getCurrentUser()).thenReturn(null);

    String messageKey = postTransferSend(transferSend(5L), 400);

    assertThat(messageKey, is(TRANSFER_REQUIRED_FIELD));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldNotSendTransferWithoutLineItems() {
    TransferSendDto transfer = transferSend(5L);
    transfer.setLineItems(Collections.emptyList());

    String messageKey = postTransferSend(transfer, 400);

    assertThat(messageKey, is(TRANSFER_NOTHING_TO_SEND));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldNotSendTransferWithZeroQuantity() {
    String messageKey = postTransferSend(transferSend(0L), 400);

    assertThat(messageKey, is(TRANSFER_INVALID_QUANTITY));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldNotSendTransferWhenAnyLineHasNoQuantity() {
    TransferSendDto transfer = transferSend(5L);
    transfer.getLineItems().add(new TransferSendDto.LineItem(
        new VersionIdentityDto(UUID.randomUUID(), 1L), null, null));

    // a missing quantity breaks the RAML schema on purpose, so it is not checked against it
    String messageKey = postTransferSend(transfer, 400, false);

    assertThat(messageKey, is(TRANSFER_INVALID_QUANTITY));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldNotSendTransferWithNegativeQuantity() {
    String messageKey = postTransferSend(transferSend(-3L), 400);

    assertThat(messageKey, is(TRANSFER_INVALID_QUANTITY));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldNotSendTransferWithoutOrderableVersion() {
    TransferSendDto transfer = transferSend(5L);
    transfer.getLineItems().get(0).getOrderable().setVersionNumber(null);

    // the request breaks the RAML schema on purpose, so it is not checked against it
    String messageKey = postTransferSend(transfer, 400, false);

    assertThat(messageKey, is(TRANSFER_REQUIRED_FIELD));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldSendTransferWithSameOrderableInDifferentLots() {
    TransferSendDto transfer = transferSend(5L);
    TransferSendDto.LineItem first = transfer.getLineItems().get(0);
    transfer.getLineItems().add(
        new TransferSendDto.LineItem(first.getOrderable(), UUID.randomUUID(), 3L));
    given(transferSendService.send(any(TransferSendDto.class), eq(user.getId())))
        .willReturn(pushedOrder());

    postTransferSend(transfer, 201);

    verify(transferSendService).send(any(TransferSendDto.class), eq(user.getId()));
  }

  @Test
  public void shouldNotSendTransferWithDuplicateOrderableAndLot() {
    TransferSendDto transfer = transferSend(5L);
    TransferSendDto.LineItem first = transfer.getLineItems().get(0);
    transfer.getLineItems().add(
        new TransferSendDto.LineItem(first.getOrderable(), first.getLotId(), 3L));

    String messageKey = postTransferSend(transfer, 400);

    assertThat(messageKey, is(TRANSFER_DUPLICATE_LINE_ITEM));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldNotSendTransferWithDuplicateOrderableWithoutLot() {
    TransferSendDto transfer = transferSend(5L);
    TransferSendDto.LineItem first = transfer.getLineItems().get(0);
    first.setLotId(null);
    transfer.getLineItems().add(new TransferSendDto.LineItem(first.getOrderable(), null, 3L));

    String messageKey = postTransferSend(transfer, 400);

    assertThat(messageKey, is(TRANSFER_DUPLICATE_LINE_ITEM));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldNotSendTransferWhenOrderableIsNotFound() {
    when(orderableService.findByIdentities(anySet())).thenReturn(Collections.emptyList());

    String messageKey = postTransferSend(transferSend(5L), 400);

    assertThat(messageKey, is(TRANSFER_ORDERABLE_NOT_FOUND));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldNotSendTransferWhenQuantityInDosesExceedsInteger() {
    // 10 doses per pack, so this is just over Integer.MAX_VALUE doses
    String messageKey = postTransferSend(transferSend(Integer.MAX_VALUE / 10L + 1), 400);

    assertThat(messageKey, is(TRANSFER_QUANTITY_TOO_LARGE));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldNotSendTransferWhenQuantityExceedsIntegerAndNetContentIsZero() {
    when(orderableService.findByIdentities(anySet())).thenAnswer(invocation -> {
      Set<VersionEntityReference> identities = invocation.getArgument(0);
      return identities.stream()
          .map(identity -> new OrderableDataBuilder()
              .withId(identity.getId())
              .withVersionNumber(identity.getVersionNumber())
              .withNetContent(0)
              .build())
          .collect(Collectors.toList());
    });

    String messageKey = postTransferSend(transferSend(Integer.MAX_VALUE + 1L), 400);

    assertThat(messageKey, is(TRANSFER_QUANTITY_TOO_LARGE));
    verify(transferSendService, never()).send(any(), any());
  }

  @Test
  public void shouldSendTransferWithLargestQuantityInDosesThatFitsInteger() {
    given(transferSendService.send(any(TransferSendDto.class), eq(user.getId())))
        .willReturn(pushedOrder());

    postTransferSend(transferSend(Integer.MAX_VALUE / 10L), 201);

    verify(transferSendService).send(any(TransferSendDto.class), eq(user.getId()));
  }

  @Test
  public void shouldReturnStockManagementErrorWhenStockEventIsRejected() {
    LocalizedMessageDto stockError = new LocalizedMessageDto();
    stockError.setMessageKey("stockmanagement.error.event.debit.quantity.exceed.soh");
    stockError.setMessage("Quantity exceeds stock on hand");
    given(transferSendService.send(any(TransferSendDto.class), eq(user.getId())))
        .willThrow(new ExternalApiException(null, stockError));

    String messageKey = postTransferSend(transferSend(5L), 400);

    assertThat(messageKey, is(stockError.getMessageKey()));
  }

  private String postTransferSend(TransferSendDto transfer, int expectedStatus) {
    return postTransferSend(transfer, expectedStatus, true);
  }

  private String postTransferSend(TransferSendDto transfer, int expectedStatus,
      boolean checkRaml) {
    String messageKey = restAssured.given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(APPLICATION_JSON_VALUE)
        .body(transfer)
        .when()
        .post(TRANSFER_SEND_URL)
        .then()
        .statusCode(expectedStatus)
        .extract().path(MESSAGE_KEY);

    if (checkRaml) {
      assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(),
          RamlMatchers.hasNoViolations());
    }
    return messageKey;
  }

  private Order pushedOrder() {
    return new OrderDataBuilder()
        .withType(OrderType.TRANSFER_PUSH)
        .withExternalId(null)
        .withStatus(OrderStatus.SHIPPED)
        .withProcessingPeriodId(null)
        .withProgramId(program.getId())
        .withSupplyingFacilityId(supplying.getId())
        .withFacilityId(requesting.getId())
        .withRequestingFacilityId(requesting.getId())
        .withReceivingFacilityId(requesting.getId())
        .withoutLineItems()
        .build();
  }

  private TransferSendDto transferSend(Long quantity) {
    TransferSendDto.LineItem lineItem = new TransferSendDto.LineItem(
        new VersionIdentityDto(UUID.randomUUID(), 1L), UUID.randomUUID(), quantity);
    return new TransferSendDto(program.getId(), supplying.getId(), requesting.getId(), null,
        new ArrayList<>(Collections.singletonList(lineItem)), null);
  }

  // the body names other facilities; the checks must still use the saved transfer request
  private void givenBodyWithOtherFacilities() {
    FacilityDto other = new FacilityDataBuilder().withName("Other")
        .withSupportedPrograms(Collections.singletonList(program)).build();
    transferRequestDto.setRequestingFacility(other);
    transferRequestDto.setFacility(other);
    transferRequestDto.setReceivingFacility(other);
    transferRequestDto.setSupplyingFacility(requesting);
  }

  private void verifyCheckedOnSavedTransferRequest() {
    verify(permissionService).canCreateTransferRequest(requesting.getId());
    verify(permissionService, times(1)).canCreateTransferRequest(any());
    verify(transferPartnerService)
        .isValidPair(supplying.getId(), requesting.getId(), program.getId());
    verify(transferPartnerService, times(1)).isValidPair(any(), any(), any());
  }

  private OrderLineItemDto lineItem(Long orderedQuantity) {
    // shaped like the line items GET /orders/{id} returns, so the RAML check accepts them
    OrderLineItemDto lineItem = new OrderLineItemDto();
    lineItem.setId(UUID.randomUUID());
    lineItem.setOrderable(new OrderableDataBuilder().build());
    lineItem.setOrderedQuantity(orderedQuantity);
    lineItem.setTotalDispensingUnits(orderedQuantity);
    return lineItem;
  }
}
