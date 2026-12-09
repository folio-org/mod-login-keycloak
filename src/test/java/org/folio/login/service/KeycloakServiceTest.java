package org.folio.login.service;

import static java.util.Collections.emptyList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.folio.login.support.TestConstants.ACCESS_TOKEN;
import static org.folio.login.support.TestConstants.AUTH_CODE;
import static org.folio.login.support.TestConstants.BEARER_TOKEN;
import static org.folio.login.support.TestConstants.CLIENT_ID;
import static org.folio.login.support.TestConstants.CLIENT_SECRET;
import static org.folio.login.support.TestConstants.PASSWORD;
import static org.folio.login.support.TestConstants.REALM;
import static org.folio.login.support.TestConstants.REFRESH_TOKEN;
import static org.folio.login.support.TestConstants.TENANT;
import static org.folio.login.support.TestConstants.USERNAME;
import static org.folio.login.support.TestConstants.USER_CREDENTIAL_ID;
import static org.folio.login.support.TestConstants.USER_ID;
import static org.folio.login.support.TestConstants.USER_UUID;
import static org.folio.login.support.TestValues.createPassword;
import static org.folio.login.support.TestValues.keycloakAuthentication;
import static org.folio.login.support.TestValues.keycloakRealmConfiguration;
import static org.folio.login.support.TestValues.loginCredentials;
import static org.folio.login.support.TestValues.loginCredentialsWithoutId;
import static org.folio.login.support.TestValues.loginRequest;
import static org.folio.login.support.TestValues.loginRequestAuthCode;
import static org.folio.login.support.TestValues.passwordResetAction;
import static org.folio.login.support.TestValues.refreshTokenRequest;
import static org.folio.login.support.TestValues.updateCredentials;
import static org.folio.login.support.TestValues.updatePassword;
import static org.folio.login.support.TestValues.userCredentials;
import static org.folio.test.security.TestJwtGenerator.generateJwtToken;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.folio.login.domain.dto.CredentialsExistence;
import org.folio.login.domain.model.KeycloakUser;
import org.folio.login.domain.model.UserCredentials;
import org.folio.login.exception.RequestValidationException;
import org.folio.login.exception.ServiceException;
import org.folio.login.exception.UnauthorizedException;
import org.folio.login.integration.kafka.LogoutEventPublisher;
import org.folio.login.integration.keycloak.KeycloakClient;
import org.folio.login.support.TestConstants;
import org.folio.spring.FolioExecutionContext;
import org.folio.spring.exception.NotFoundException;
import org.folio.test.types.UnitTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.OAuth2Constants;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.ObjectMapper;

@UnitTest
@ExtendWith(MockitoExtension.class)
class KeycloakServiceTest {

  public static final String KEYCLOAK_USER_ID = UUID.randomUUID().toString();
  @Mock private KeycloakClient keycloakClient;
  @Mock private AdminTokenService adminTokenService;
  @Mock private KeycloakUserService userService;
  @Mock private FolioExecutionContext folioExecutionContext;
  @Mock private RealmConfigurationProvider realmConfigurationProvider;
  @Mock private LogoutEventPublisher logoutEventPublisher;
  @Spy private ObjectMapper objectMapper = new ObjectMapper();
  @InjectMocks private KeycloakService keycloakService;

  @Test
  void getUserToken_positive() {
    var requestData = loginRequest(USERNAME, PASSWORD, CLIENT_ID, CLIENT_SECRET);
    var realmConfiguration = keycloakRealmConfiguration();

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(realmConfiguration);
    when(keycloakClient.callTokenEndpoint(TENANT, requestData, null, null))
      .thenReturn(keycloakAuthentication());

    var result = keycloakService.getUserToken(loginCredentials(), null, null);

    assertThat(result).isEqualTo(keycloakAuthentication());
  }

  @Test
  void getTokenByAuthCodeFlow_positive() {
    var requestData = loginRequestAuthCode(AUTH_CODE, CLIENT_ID, CLIENT_SECRET, "localhost");
    var realmConfiguration = keycloakRealmConfiguration();

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(realmConfiguration);
    when(keycloakClient.callTokenEndpoint(TENANT, requestData, null, null))
      .thenReturn(keycloakAuthentication());

    var result = keycloakService.getTokenAuthCodeFlow(AUTH_CODE, "localhost", null, null);

    assertThat(result).isEqualTo(keycloakAuthentication());
  }

  @Test
  void getTokenByAuthCodeFlow_negative_keycloakError() {
    var requestData = loginRequestAuthCode(AUTH_CODE, CLIENT_ID, CLIENT_SECRET, "localhost");
    var realmConfiguration = keycloakRealmConfiguration();

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(realmConfiguration);
    when(keycloakClient.callTokenEndpoint(TENANT, requestData, null, null))
      .thenThrow(RestClientException.class);

    assertThatThrownBy(() ->
      keycloakService.getTokenAuthCodeFlow(AUTH_CODE, "localhost", null, null))
      .isInstanceOf(ServiceException.class)
      .hasMessage("Failed to obtain a token");
  }

  @Test
  void getTokenByAuthCodeFlow_negative_invalidGrantBadRequest() {
    var requestData = loginRequestAuthCode(AUTH_CODE, CLIENT_ID, CLIENT_SECRET, "localhost");
    var realmConfiguration = keycloakRealmConfiguration();
    var invalidGrantResponse = "{\"error\":\"invalid_grant\",\"error_description\":\"Code not valid\"}";

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(realmConfiguration);
    when(keycloakClient.callTokenEndpoint(TENANT, requestData, null, null))
      .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "Bad Request", HttpHeaders.EMPTY,
        invalidGrantResponse.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

    assertThatThrownBy(() -> keycloakService.getTokenAuthCodeFlow(AUTH_CODE, "localhost", null, null))
      .isInstanceOf(ServiceException.class)
      .hasMessage("Failed to obtain a token");
  }

  @Test
  void getUserToken_negative_KeycloakError() {
    var requestData = loginRequest(USERNAME, PASSWORD, CLIENT_ID, CLIENT_SECRET);
    var realmConfig = keycloakRealmConfiguration();

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(realmConfig);
    when(keycloakClient.callTokenEndpoint(TENANT, requestData, null, null))
      .thenThrow(RestClientException.class);

    var credentials = loginCredentials();
    assertThatThrownBy(() -> keycloakService.getUserToken(credentials, null, null))
      .isInstanceOf(ServiceException.class)
      .hasMessage("Failed to obtain a token");
  }

  @Test
  void getUserToken_negative_unauthorizedException() {
    var requestData = loginRequest(USERNAME, PASSWORD, CLIENT_ID, CLIENT_SECRET);
    var realmConfig = keycloakRealmConfiguration();

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(realmConfig);
    when(keycloakClient.callTokenEndpoint(TENANT, requestData, null, null))
      .thenThrow(HttpClientErrorException.Unauthorized.class);

    var credentials = loginCredentials();
    assertThatThrownBy(() -> keycloakService.getUserToken(credentials, null, null))
      .isInstanceOf(UnauthorizedException.class)
      .hasMessage("Unauthorized error");
  }

  @Test
  void getUserToken_negative_invalidGrantBadRequest() {
    var requestData = loginRequest(USERNAME, PASSWORD, CLIENT_ID, CLIENT_SECRET);
    var realmConfig = keycloakRealmConfiguration();
    var invalidGrantResponse = "{\"error\":\"invalid_grant\",\"error_description\":\"Invalid user credentials\"}";

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(realmConfig);
    when(keycloakClient.callTokenEndpoint(TENANT, requestData, null, null))
      .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "Bad Request", HttpHeaders.EMPTY,
        invalidGrantResponse.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

    var credentials = loginCredentials();
    assertThatThrownBy(() -> keycloakService.getUserToken(credentials, null, null))
      .isInstanceOf(UnauthorizedException.class)
      .hasMessage("Unauthorized error");
  }

  @Test
  void getUserToken_negative_badRequestWithoutInvalidGrant() {
    var requestData = loginRequest(USERNAME, PASSWORD, CLIENT_ID, CLIENT_SECRET);
    var realmConfig = keycloakRealmConfiguration();
    var badRequestResponse = "{\"error\":\"invalid_request\",\"error_description\":\"Missing parameter\"}";

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(realmConfig);
    when(keycloakClient.callTokenEndpoint(TENANT, requestData, null, null))
      .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "Bad Request", HttpHeaders.EMPTY,
        badRequestResponse.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

    var credentials = loginCredentials();
    assertThatThrownBy(() -> keycloakService.getUserToken(credentials, null, null))
      .isInstanceOf(ServiceException.class)
      .hasMessage("Failed to obtain a token");
  }

  @Test
  void updateCredentials_positive() {
    var authenticatedKeycloakUser = keycloakUserWithUsername(USERNAME);
    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserWithUserIdAttr(USER_ID, BEARER_TOKEN)).thenReturn(authenticatedKeycloakUser);
    when(userService.findKeycloakUserIdByUserId(USER_ID, BEARER_TOKEN)).thenReturn(TestConstants.KEYCLOAK_USER_ID);
    stubVerifyCurrentPassword(authenticatedKeycloakUser, PASSWORD, true);

    var updateCredentials = updateCredentials();
    keycloakService.updateCredentials(null, null, updateCredentials);

    verify(keycloakClient).updateCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, updatePassword(), BEARER_TOKEN);
    // The password-verification login must not leave a lingering session, and must not be reported
    // as a real logout (no Kafka event).
    verify(keycloakClient).logout(eq(TENANT), any());
    verify(logoutEventPublisher, never()).publishLogoutEvent(any());
  }

  @Test
  void updateCredentials_positive_verificationSessionRevokeFails() {
    // The password was already proven correct by the verification login; a failure to revoke that
    // session afterward must not block the actual password change.
    var authenticatedKeycloakUser = keycloakUserWithUsername(USERNAME);
    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserWithUserIdAttr(USER_ID, BEARER_TOKEN)).thenReturn(authenticatedKeycloakUser);
    when(userService.findKeycloakUserIdByUserId(USER_ID, BEARER_TOKEN)).thenReturn(TestConstants.KEYCLOAK_USER_ID);
    stubVerifyCurrentPassword(authenticatedKeycloakUser, PASSWORD, true);
    doThrow(RestClientException.class).when(keycloakClient).logout(eq(TENANT), any());

    var updateCredentials = updateCredentials();
    keycloakService.updateCredentials(null, null, updateCredentials);

    verify(keycloakClient).updateCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, updatePassword(), BEARER_TOKEN);
  }

  @Test
  void updateCredentials_negative_usernameInBodyDoesNotMatchUserId() {
    var updateCredentials = updateCredentials().username("someone-else");
    var resolvedKeycloakUser = keycloakUserWithUsername(USERNAME);

    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserWithUserIdAttr(USER_ID, BEARER_TOKEN)).thenReturn(resolvedKeycloakUser);

    assertThatThrownBy(() -> keycloakService.updateCredentials(null, null, updateCredentials))
      .isInstanceOf(RequestValidationException.class);

    verify(keycloakClient, never()).updateCredentials(any(), any(), any(), any());
  }

  @Test
  void updateCredentials_positive_usernameInBodyDiffersOnlyInCase() {
    // Keycloak always stores/returns usernames lowercased, regardless of how they were created,
    // so a body username differing only in case from the authenticated user's must still match.
    var authenticatedKeycloakUser = keycloakUserWithUsername(USERNAME);
    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserWithUserIdAttr(USER_ID, BEARER_TOKEN)).thenReturn(authenticatedKeycloakUser);
    when(userService.findKeycloakUserIdByUserId(USER_ID, BEARER_TOKEN)).thenReturn(TestConstants.KEYCLOAK_USER_ID);
    stubVerifyCurrentPassword(authenticatedKeycloakUser, PASSWORD, true);

    var updateCredentials = updateCredentials().username(USERNAME.toUpperCase());
    keycloakService.updateCredentials(null, null, updateCredentials);

    verify(keycloakClient).updateCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, updatePassword(), BEARER_TOKEN);
  }

  @Test
  void updateCredentials_negative_wrongCurrentPassword() {
    var authenticatedKeycloakUser = keycloakUserWithUsername(USERNAME);

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserWithUserIdAttr(USER_ID, BEARER_TOKEN)).thenReturn(authenticatedKeycloakUser);
    stubVerifyCurrentPassword(authenticatedKeycloakUser, PASSWORD, false);

    // Reproduces the fix: an anonymous/forged "current password" must never change the password.
    var updateCredentials = updateCredentials();
    assertThatThrownBy(() -> keycloakService.updateCredentials(null, null, updateCredentials))
      .isInstanceOf(UnauthorizedException.class);

    verify(keycloakClient, never()).updateCredentials(any(), any(), any(), any());
  }

  @Test
  void updateCredentials_negative_blankCurrentPassword() {
    var updateCredentials = updateCredentials().password("");
    var authenticatedKeycloakUser = keycloakUserWithUsername(USERNAME);

    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserWithUserIdAttr(USER_ID, BEARER_TOKEN)).thenReturn(authenticatedKeycloakUser);

    assertThatThrownBy(() -> keycloakService.updateCredentials(null, null, updateCredentials))
      .isInstanceOf(RequestValidationException.class);

    verify(keycloakClient, never()).updateCredentials(any(), any(), any(), any());
  }

  private static KeycloakUser keycloakUserWithUsername(String username) {
    var keycloakUser = new KeycloakUser();
    keycloakUser.setId(TestConstants.KEYCLOAK_USER_ID);
    keycloakUser.setUserName(username);
    return keycloakUser;
  }

  private void stubVerifyCurrentPassword(KeycloakUser authenticatedKeycloakUser, String currentPassword,
    boolean valid) {
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(keycloakRealmConfiguration());
    var requestData = loginRequest(authenticatedKeycloakUser.getUserName(), currentPassword, CLIENT_ID, CLIENT_SECRET);
    if (valid) {
      when(keycloakClient.callTokenEndpoint(TENANT, requestData, null, null)).thenReturn(keycloakAuthentication());
    } else {
      when(keycloakClient.callTokenEndpoint(TENANT, requestData, null, null))
        .thenThrow(HttpClientErrorException.Unauthorized.class);
    }
  }

  void changePassword() {
    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserIdByUserId(USER_ID, BEARER_TOKEN)).thenReturn(TestConstants.KEYCLOAK_USER_ID);
  }

  @Test
  void resetPassword_positive() {
    var passResetAction = passwordResetAction();
    changePassword();
    keycloakService.resetPassword(passResetAction, USER_ID);
    verify(keycloakClient).updateCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, updatePassword(), BEARER_TOKEN);
  }

  @Test
  void updateCredentials_negative_keycloakError() {
    var updateCredentials = updateCredentials();

    when(adminTokenService.getAdminToken(null, null)).thenThrow(RestClientException.class);

    assertThatThrownBy(() -> keycloakService.updateCredentials(null, null, updateCredentials))
      .isInstanceOf(ServiceException.class)
      .hasMessage("Failed to update credentials for a user: " + USER_ID);
  }

  @Test
  void resetPassword_negative_keycloakError() {
    var passwordResetAction = passwordResetAction();

    when(adminTokenService.getAdminToken(null, null)).thenThrow(RestClientException.class);

    assertThatThrownBy(
      () -> keycloakService.resetPassword(passwordResetAction, USER_ID))
      .isInstanceOf(ServiceException.class)
      .hasMessage("Failed to reset password for a user: " + USER_ID);
  }

  @Test
  void createAuthCredentials_positive() {
    var kcUser = new KeycloakUser();
    kcUser.setId(TestConstants.KEYCLOAK_USER_ID);

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserByUsername(USERNAME, BEARER_TOKEN)).thenReturn(kcUser);
    when(keycloakClient.getUserCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, BEARER_TOKEN))
      .thenReturn(emptyList());
    doNothing().when(keycloakClient)
      .updateCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, createPassword(), BEARER_TOKEN);

    keycloakService.createAuthCredentials(loginCredentialsWithoutId());

    verify(keycloakClient).updateCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, createPassword(), BEARER_TOKEN);
  }

  @Test
  void createAuthCredentials_negative_keycloakError() {
    when(adminTokenService.getAdminToken(null, null)).thenThrow(RestClientException.class);

    var credentials = loginCredentials();
    assertThatThrownBy(() -> keycloakService.createAuthCredentials(credentials))
      .isInstanceOf(ServiceException.class)
      .hasMessage("Failed to create auth credentials for a username: " + USERNAME);
  }

  @Test
  void createAuthCredentials_negative_credentialsExist() {
    var kcUser = new KeycloakUser();
    kcUser.setId(TestConstants.KEYCLOAK_USER_ID);

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(userService.findKeycloakUserIdByUserId(USER_ID, BEARER_TOKEN)).thenReturn(TestConstants.KEYCLOAK_USER_ID);
    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(keycloakClient.getUserCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, BEARER_TOKEN)).thenReturn(
      List.of(userCredentials()));

    var credentials = loginCredentials();
    assertThatThrownBy(() -> keycloakService.createAuthCredentials(credentials))
      .isInstanceOf(RequestValidationException.class)
      .hasMessage("There already exists credentials for a user: " + USERNAME);
  }

  @Test
  void deleteCredentials_positive() {
    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserIdByUserId(USER_ID, BEARER_TOKEN)).thenReturn(TestConstants.KEYCLOAK_USER_ID);
    when(keycloakClient.getUserCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, BEARER_TOKEN)).thenReturn(
      List.of(userCredentials()));

    keycloakService.deleteAuthCredentials(USER_ID);

    verify(keycloakClient).deleteUsersCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, USER_CREDENTIAL_ID,
      BEARER_TOKEN);
  }

  @Test
  void deleteCredentials_keycloakError() {
    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenThrow(RestClientException.class);

    assertThatThrownBy(() -> keycloakService.deleteAuthCredentials(USER_ID))
      .isInstanceOf(ServiceException.class)
      .hasMessage("Failed to delete credentials for a user: " + USER_ID);
  }

  @Test
  void deleteCredentials_credentialsNotFound() {
    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserIdByUserId(USER_ID, BEARER_TOKEN)).thenReturn(TestConstants.KEYCLOAK_USER_ID);
    when(keycloakClient.getUserCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, BEARER_TOKEN)).thenReturn(
      emptyList());

    assertThatThrownBy(() -> keycloakService.deleteAuthCredentials(USER_ID))
      .isInstanceOf(EntityNotFoundException.class)
      .hasMessage("No credentials for userId " + USER_ID + " found");
  }

  @Test
  void checkCredentialsExistence_positive() {
    var result = checkCredentialsExistence(List.of(userCredentials()));
    assertTrue(result.getCredentialsExist());
  }

  @Test
  void checkCredentialsExistence_positive_returnFalse() {
    var result = checkCredentialsExistence(emptyList());
    assertFalse(result.getCredentialsExist());
  }

  private CredentialsExistence checkCredentialsExistence(List<UserCredentials> list) {
    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserIdByUserId(USER_ID, BEARER_TOKEN)).thenReturn(TestConstants.KEYCLOAK_USER_ID);

    when(keycloakClient.getUserCredentials(REALM, TestConstants.KEYCLOAK_USER_ID, BEARER_TOKEN)).thenReturn(list);

    return keycloakService.checkCredentialExistence(USER_ID);
  }

  @Test
  void checkCredentialsExistence_negative_keycloakError() {
    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenThrow(RestClientException.class);

    assertThatThrownBy(() -> keycloakService.checkCredentialExistence(USER_ID))
      .isInstanceOf(ServiceException.class)
      .hasMessage("Failed to get credentials for a user: " + USER_ID);
  }

  @Test
  void checkCredentialsExistence_negative_userNotFound() {
    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(adminTokenService.getAdminToken(null, null)).thenReturn(BEARER_TOKEN);
    when(userService.findKeycloakUserIdByUserId(USER_ID, BEARER_TOKEN))
      .thenThrow(new NotFoundException("User not found"));

    assertThatThrownBy(() -> keycloakService.checkCredentialExistence(USER_ID))
      .isInstanceOf(NotFoundException.class)
      .hasMessageContaining("User not found");
  }

  @Test
  void logout_positive() {
    var realmConfiguration = keycloakRealmConfiguration();

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(realmConfiguration);

    keycloakService.logout(REFRESH_TOKEN);

    ArgumentCaptor<MultiValueMap<String, String>> tokenRequestCaptor = ArgumentCaptor.captor();
    verify(keycloakClient).logout(eq(TENANT), tokenRequestCaptor.capture());

    var expectedForm = new LinkedMultiValueMap<String, String>();
    expectedForm.add(OAuth2Constants.REFRESH_TOKEN, REFRESH_TOKEN);
    expectedForm.add(OAuth2Constants.CLIENT_ID, CLIENT_ID);
    expectedForm.add(OAuth2Constants.CLIENT_SECRET, CLIENT_SECRET);

    var actual = tokenRequestCaptor.getValue();
    assertThat(actual).isEqualTo(expectedForm);
    verify(logoutEventPublisher).publishLogoutEvent(REFRESH_TOKEN);
  }

  @Test
  void logoutAll_positive() {
    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(folioExecutionContext.getUserId()).thenReturn(USER_UUID);
    when(adminTokenService.getAdminToken(any(), any())).thenReturn(ACCESS_TOKEN);
    when(userService.findKeycloakUserIdByUserId(USER_ID, ACCESS_TOKEN)).thenReturn(KEYCLOAK_USER_ID);

    keycloakService.logoutAll();

    verify(keycloakClient).logoutAll(TENANT, KEYCLOAK_USER_ID, ACCESS_TOKEN);
    verify(logoutEventPublisher).publishLogoutAllEvent(KEYCLOAK_USER_ID);
  }

  @Test
  void refreshToken_positive() {
    var refreshToken = generateJwtToken("http://localhost:8081", TENANT);
    var requestData = refreshTokenRequest(refreshToken);
    var realmConfiguration = keycloakRealmConfiguration();
    var keycloakAuth = keycloakAuthentication();

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(realmConfiguration);
    when(keycloakClient.callTokenEndpoint(any(), any(), any(), any()))
      .thenReturn(keycloakAuth);

    var actualAuth = keycloakService.refreshToken(refreshToken);
    assertThat(actualAuth).isEqualTo(keycloakAuth);

    ArgumentCaptor<MultiValueMap<String, String>> captor = ArgumentCaptor.captor();
    verify(keycloakClient).callTokenEndpoint(eq(TENANT), captor.capture(), any(), any());

    var actualTokenRequestPayload = captor.getValue();
    assertThat(actualTokenRequestPayload).isEqualTo(requestData);
  }

  @Test
  void refreshToken_negative_invalidGrantBadRequest() {
    var refreshToken = generateJwtToken("http://localhost:8081", TENANT);
    var invalidGrantResponse = "{\"error\":\"invalid_grant\",\"error_description\":\"Invalid refresh token\"}";
    var realmConfiguration = keycloakRealmConfiguration();

    when(folioExecutionContext.getTenantId()).thenReturn(TENANT);
    when(realmConfigurationProvider.getRealmConfiguration()).thenReturn(realmConfiguration);
    when(keycloakClient.callTokenEndpoint(any(), any(), any(), any()))
      .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "Bad Request", HttpHeaders.EMPTY,
        invalidGrantResponse.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

    assertThatThrownBy(() -> keycloakService.refreshToken(refreshToken))
      .isInstanceOf(ServiceException.class)
      .hasMessage("Failed to obtain a token");
  }
}
