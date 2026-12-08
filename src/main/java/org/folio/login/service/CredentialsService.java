package org.folio.login.service;

import static org.apache.commons.lang3.StringUtils.isNotEmpty;

import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.folio.login.domain.dto.CredentialsExistence;
import org.folio.login.domain.dto.LoginCredentials;
import org.folio.login.domain.dto.UpdateCredentials;
import org.folio.login.exception.UnauthorizedException;
import org.folio.login.integration.users.UsersKeycloakClient;
import org.folio.spring.FolioExecutionContext;
import org.folio.spring.exception.NotFoundException;
import org.springframework.stereotype.Service;

@Log4j2
@Service
@RequiredArgsConstructor
public class CredentialsService {

  private final KeycloakService keycloakService;
  private final UsersKeycloakClient usersKeycloakClient;
  private final FolioExecutionContext folioExecutionContext;

  public void createAuthCredentials(LoginCredentials loginCredentials) {
    if (isNotEmpty(loginCredentials.getUserId())) {
      usersKeycloakClient.createAuthUserInfo(loginCredentials.getUserId());
    }
    keycloakService.createAuthCredentials(loginCredentials);
    log.info("Password created [actorUserId: {}, targetUserId: {}]",
      folioExecutionContext.getUserId(), loginCredentials.getUserId());
  }

  public void deleteAuthCredentials(String userId) {
    keycloakService.deleteAuthCredentials(userId);
  }

  /**
   * Changes the authenticated caller's own password.
   *
   * <p>The target user is always the caller identified by the access token — {@code updateCredentials}'
   * {@code userId}/{@code username}, if present, are only validated against that identity (see
   * {@link KeycloakService#updateCredentials}), never used to pick a different target. This closes a
   * previous flaw where an unauthenticated request could change any user's password by supplying their
   * username, without proving knowledge of the current password.</p>
   *
   * @param updateCredentials - update credentials
   * @param userAgent         - user-agent header value
   * @param forwardedFor      - x-forwarded-for header value
   */
  public void updateCredentials(UpdateCredentials updateCredentials, String userAgent, String forwardedFor) {
    var authenticatedUserId = requireAuthenticatedUserId();

    usersKeycloakClient.createAuthUserInfo(authenticatedUserId);
    keycloakService.updateCredentials(userAgent, forwardedFor, updateCredentials, authenticatedUserId);
    log.info("Password changed [actorUserId: {}, targetUserId: {}]", authenticatedUserId, authenticatedUserId);
  }

  private String requireAuthenticatedUserId() {
    var userId = folioExecutionContext.getUserId();
    if (userId == null) {
      throw new UnauthorizedException("Authenticated user id was not found in the access token", null);
    }
    return userId.toString();
  }

  public CredentialsExistence checkCredentialsExistence(String userId) {
    try {
      return keycloakService.checkCredentialExistence(userId);
    } catch (NotFoundException e) {
      return new CredentialsExistence(false);
    }
  }
}
