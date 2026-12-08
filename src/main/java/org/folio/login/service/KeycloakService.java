package org.folio.login.service;

import static org.apache.commons.lang3.StringUtils.isEmpty;
import static org.apache.commons.lang3.StringUtils.isNotEmpty;
import static org.folio.login.util.JwtUtils.extractTenant;
import static org.folio.login.util.TokenRequestHelper.prepareCodeRequestBody;
import static org.folio.login.util.TokenRequestHelper.prepareRefreshRequestBody;
import static org.keycloak.OAuth2Constants.CLIENT_ID;
import static org.keycloak.OAuth2Constants.CLIENT_SECRET;
import static org.keycloak.OAuth2Constants.REFRESH_TOKEN;

import jakarta.persistence.EntityNotFoundException;
import jakarta.ws.rs.BadRequestException;
import java.util.HashMap;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.folio.common.utils.OkapiHeaders;
import org.folio.login.domain.dto.CredentialsExistence;
import org.folio.login.domain.dto.LoginCredentials;
import org.folio.login.domain.dto.PasswordResetAction;
import org.folio.login.domain.dto.UpdateCredentials;
import org.folio.login.domain.model.KeycloakAuthentication;
import org.folio.login.domain.model.KeycloakUser;
import org.folio.login.domain.model.PasswordCredential;
import org.folio.login.domain.model.UserCredentials;
import org.folio.login.exception.RequestValidationException;
import org.folio.login.exception.ServiceException;
import org.folio.login.exception.UnauthorizedException;
import org.folio.login.integration.kafka.LogoutEventPublisher;
import org.folio.login.integration.keycloak.KeycloakClient;
import org.folio.login.util.TokenRequestHelper;
import org.folio.spring.FolioExecutionContext;
import org.folio.spring.scope.FolioExecutionContextSetter;
import org.keycloak.representations.idm.OAuth2ErrorRepresentation;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.ObjectMapper;

@Log4j2
@Service
@RequiredArgsConstructor
public class KeycloakService {

  private static final String GRANT_TYPE_PASSWORD = "password";
  private static final String INVALID_GRANT = "invalid_grant";

  private final AdminTokenService adminTokenService;
  private final KeycloakUserService keycloakUserService;
  private final KeycloakClient keycloakClient;
  private final FolioExecutionContext folioExecutionContext;
  private final RealmConfigurationProvider realmConfigurationProvider;
  private final LogoutEventPublisher logoutEventPublisher;
  private final ObjectMapper objectMapper;

  public KeycloakAuthentication getUserToken(LoginCredentials credentials, String userAgent, String forwardedFor) {
    var realmConfiguration = realmConfigurationProvider.getRealmConfiguration();
    var requestData = TokenRequestHelper.preparePasswordRequestBody(credentials, realmConfiguration);
    return getToken(userAgent, forwardedFor, requestData, TokenRequestType.PASSWORD);
  }

  public void logout(String refreshToken) {
    var realm = realmConfigurationProvider.getRealmConfiguration();
    var form = new LinkedMultiValueMap<String, String>();
    form.add(REFRESH_TOKEN, refreshToken);
    form.add(CLIENT_ID, realm.getClientId());
    form.add(CLIENT_SECRET, realm.getClientSecret());

    logoutEventPublisher.publishLogoutEvent(refreshToken);
    var tenantId = folioExecutionContext.getTenantId();
    keycloakClient.logout(tenantId, form);
  }

  public void logoutAll() {
    var userId = folioExecutionContext.getUserId();
    if (userId == null) {
      throw new BadRequestException("User id is not found");
    }
    log.debug("Logging out all user sessions [userId: {}]", userId);
    var tenantId = folioExecutionContext.getTenantId();
    var token = adminTokenService.getAdminToken(null, null);
    var keycloakUserId = keycloakUserService.findKeycloakUserIdByUserId(userId.toString(), token);

    logoutEventPublisher.publishLogoutAllEvent(keycloakUserId);
    keycloakClient.logoutAll(tenantId, keycloakUserId, token);
  }

  /**
   * Refreshes the access token using the refresh token. The original realm is extracted from the refresh token. The
   * `x-okapi-tenant` header is overridden with the tenant from the refresh token.
   *
   * @param refreshToken the refresh token
   * @return the refreshed access token
   */
  public KeycloakAuthentication refreshToken(String refreshToken) {
    var headers = new HashMap<>(folioExecutionContext.getAllHeaders());
    headers.put(OkapiHeaders.TENANT, List.of(extractTenant(refreshToken)));
    try (var ctx = new FolioExecutionContextSetter(folioExecutionContext.getFolioModuleMetadata(), headers)) {
      var realmConfiguration = realmConfigurationProvider.getRealmConfiguration();
      var requestData = prepareRefreshRequestBody(refreshToken, realmConfiguration);
      return getToken(null, null, requestData, TokenRequestType.REFRESH_TOKEN);
    }
  }

  public KeycloakAuthentication getTokenAuthCodeFlow(String code, String redirectUri, String userAgent,
    String forwardedFor) {
    var realmConfiguration = realmConfigurationProvider.getRealmConfiguration();
    var requestData = prepareCodeRequestBody(code, redirectUri, realmConfiguration);
    return getToken(userAgent, forwardedFor, requestData, TokenRequestType.AUTHORIZATION_CODE);
  }

  /**
   * Changes the authenticated caller's own password.
   *
   * <p>The target user is always the one identified by {@code authenticatedUserId}, which the caller derives
   * from the caller's own verified access token — never from client-supplied input. A {@code userId} or
   * {@code username} present in {@code updateCredentials} is only cross-checked against that identity,
   * never used to select a different target. The supplied {@code password} must match the user's current
   * Keycloak password (verified via a password-grant request) before the new password is applied; this
   * both proves possession of the old password and ensures a stolen/forged client-supplied value can
   * never be used to take over another account.</p>
   *
   * @param userAgent            - user-agent header value, forwarded to Keycloak for the verification login
   * @param forwardedFor         - x-forwarded-for header value, forwarded to Keycloak for the verification login
   * @param updateCredentials    - requested credentials update
   * @param authenticatedUserId  - FOLIO user id of the authenticated caller, from the access token
   */
  public void updateCredentials(String userAgent, String forwardedFor, UpdateCredentials updateCredentials,
    String authenticatedUserId) {
    validateUserIdMatchesAuthenticatedUser(updateCredentials.getUserId(), authenticatedUserId);

    var message = "Failed to update credentials for a user: " + authenticatedUserId;
    KeycloakUser keycloakUser;
    try {
      var adminToken = adminTokenService.getAdminToken(null, null);
      keycloakUser = keycloakUserService.findKeycloakUserByUserId(authenticatedUserId, adminToken);
    } catch (RestClientException cause) {
      throw new ServiceException(message, cause);
    }

    validateUsernameMatchesAuthenticatedUser(updateCredentials.getUsername(), keycloakUser.getUserName());
    verifyCurrentPassword(keycloakUser.getUserName(), updateCredentials.getPassword(), userAgent, forwardedFor);

    changePassword(authenticatedUserId, updateCredentials.getNewPassword(), message);
  }

  private static void validateUserIdMatchesAuthenticatedUser(String bodyUserId, String authenticatedUserId) {
    if (isNotEmpty(bodyUserId) && !bodyUserId.equalsIgnoreCase(authenticatedUserId)) {
      throw new RequestValidationException(
        "Provided userId does not match the authenticated user", "userId", bodyUserId);
    }
  }

  private static void validateUsernameMatchesAuthenticatedUser(String bodyUsername, String authenticatedUsername) {
    if (isNotEmpty(bodyUsername) && !bodyUsername.equals(authenticatedUsername)) {
      throw new RequestValidationException(
        "Provided username does not match the authenticated user", "username", bodyUsername);
    }
  }

  private void verifyCurrentPassword(String username, String currentPassword, String userAgent,
    String forwardedFor) {
    if (isEmpty(currentPassword)) {
      throw new RequestValidationException("Current password is required to change credentials",
        "password", null);
    }

    // Reuses the normal login path (password grant) purely to verify the caller actually knows the
    // current password. An invalid password surfaces as UnauthorizedException, same as a failed login.
    var verificationCredentials = new LoginCredentials(currentPassword).username(username);
    getUserToken(verificationCredentials, userAgent, forwardedFor);
  }

  public void createAuthCredentials(LoginCredentials loginCredentials) {
    var userId = loginCredentials.getUserId();
    var userName = loginCredentials.getUsername();
    try {
      var token = adminTokenService.getAdminToken(null, null);
      var tenantId = folioExecutionContext.getTenantId();
      var keycloakUserId = isNotEmpty(userId)
        ? keycloakUserService.findKeycloakUserIdByUserId(userId, token)
        : keycloakUserService.findKeycloakUserByUsername(userName, token).getId();
      var userCredentials = keycloakClient.getUserCredentials(tenantId, keycloakUserId, token);

      if (!userCredentials.isEmpty()) {
        throw new RequestValidationException("There already exists credentials for a user: " + userName,
          "username", userName);
      }

      var newPassword = PasswordCredential.of(false, GRANT_TYPE_PASSWORD, loginCredentials.getPassword());
      keycloakClient.updateCredentials(tenantId, keycloakUserId, newPassword, token);
    } catch (RestClientException cause) {
      throw new ServiceException("Failed to create auth credentials for a username: " + userName, cause);
    }
  }

  public void deleteAuthCredentials(String userId) {
    var tenantId = folioExecutionContext.getTenantId();
    try {
      var token = adminTokenService.getAdminToken(null, null);
      var keycloakUserId = keycloakUserService.findKeycloakUserIdByUserId(userId, token);
      var userCredentials = keycloakClient.getUserCredentials(tenantId, keycloakUserId, token)
        .stream()
        .filter(credentials -> credentials.getType().equals(GRANT_TYPE_PASSWORD))
        .map(UserCredentials::getId)
        .toList();
      if (userCredentials.isEmpty()) {
        throw new EntityNotFoundException("No credentials for userId " + userId + " found");
      }
      keycloakClient.deleteUsersCredentials(tenantId, keycloakUserId, userCredentials.get(0), token);
    } catch (RestClientException cause) {
      throw new ServiceException("Failed to delete credentials for a user: " + userId, cause);
    }
  }

  public CredentialsExistence checkCredentialExistence(String userId) {
    var tenantId = folioExecutionContext.getTenantId();
    try {
      var token = adminTokenService.getAdminToken(null, null);
      var keycloakUserId = keycloakUserService.findKeycloakUserIdByUserId(userId, token);
      var userCredentials = keycloakClient.getUserCredentials(tenantId, keycloakUserId, token);
      return new CredentialsExistence().credentialsExist(!userCredentials.isEmpty());
    } catch (RestClientException cause) {
      throw new ServiceException("Failed to get credentials for a user: " + userId, cause);
    }
  }

  public void resetPassword(PasswordResetAction passwordResetAction, String userId) {
    changePassword(userId, passwordResetAction.getNewPassword(), "Failed to reset password for a user: " + userId);
  }

  private void changePassword(String userId, String newPassword, String message) {
    var tenantId = folioExecutionContext.getTenantId();
    try {
      var token = adminTokenService.getAdminToken(null, null);
      var keycloakUserId = keycloakUserService.findKeycloakUserIdByUserId(userId, token);
      var kcPasswordReset = PasswordCredential.of(false, GRANT_TYPE_PASSWORD, newPassword);
      keycloakClient.updateCredentials(tenantId, keycloakUserId, kcPasswordReset, token);
    } catch (RestClientException cause) {
      throw new ServiceException(message, cause);
    }
  }

  private KeycloakAuthentication getToken(String userAgent, String forwardedFor,
    MultiValueMap<String, String> payload, TokenRequestType requestType) {
    var tenantId = folioExecutionContext.getTenantId();
    try {
      return keycloakClient.callTokenEndpoint(tenantId, payload, userAgent, forwardedFor);
    } catch (HttpClientErrorException.Unauthorized e) {
      throw new UnauthorizedException("Unauthorized error", e);
    } catch (RestClientException cause) {
      if (requestType == TokenRequestType.PASSWORD && isInvalidGrant(cause)) {
        throw new UnauthorizedException("Unauthorized error", cause);
      }
      throw new ServiceException("Failed to obtain a token", cause);
    }
  }

  private boolean isInvalidGrant(Throwable cause) {
    if (!(cause instanceof HttpClientErrorException.BadRequest badRequest)) {
      return false;
    }

    try {
      var payload = objectMapper.readValue(badRequest.getResponseBodyAsString(), OAuth2ErrorRepresentation.class);
      return INVALID_GRANT.equals(payload.getError());
    } catch (Exception e) {
      log.warn("Failed to parse token error response body", e);
      return false;
    }
  }

  private enum TokenRequestType {
    PASSWORD,
    AUTHORIZATION_CODE,
    REFRESH_TOKEN
  }
}
