package org.folio.login.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.folio.login.support.TestConstants.USER_ID;
import static org.folio.login.support.TestConstants.USER_UUID;
import static org.folio.login.support.TestValues.loginCredentials;
import static org.folio.login.support.TestValues.updateCredentials;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.folio.login.domain.dto.CredentialsExistence;
import org.folio.login.exception.UnauthorizedException;
import org.folio.login.integration.users.UsersKeycloakClient;
import org.folio.spring.FolioExecutionContext;
import org.folio.spring.exception.NotFoundException;
import org.folio.test.types.UnitTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@UnitTest
@ExtendWith(MockitoExtension.class)
class CredentialsServiceTest {

  @Mock private KeycloakService keycloakService;
  @Mock private UsersKeycloakClient usersKeycloakClient;
  @Mock private FolioExecutionContext folioExecutionContext;
  @InjectMocks private CredentialsService credentialsService;

  @Test
  void createCredentials_positive() {
    doNothing().when(usersKeycloakClient).createAuthUserInfo(loginCredentials().getUserId());
    doNothing().when(keycloakService).createAuthCredentials(loginCredentials());
    credentialsService.createAuthCredentials(loginCredentials());
    verify(keycloakService).createAuthCredentials(loginCredentials());
  }

  @Test
  void deleteCredentials_positive() {
    doNothing().when(keycloakService).deleteAuthCredentials(USER_ID);
    credentialsService.deleteAuthCredentials(USER_ID);
    verify(keycloakService).deleteAuthCredentials(USER_ID);
  }

  @Test
  void updateCredentials_positive() {
    var updateCredentials = updateCredentials();
    var userAgent = "user-agent-test";
    var forwardedFor = "forwarded-for-test";

    when(folioExecutionContext.getUserId()).thenReturn(USER_UUID);
    doNothing().when(usersKeycloakClient).createAuthUserInfo(USER_ID);
    doNothing().when(keycloakService).updateCredentials(userAgent, forwardedFor, updateCredentials, USER_ID);

    credentialsService.updateCredentials(updateCredentials, userAgent, forwardedFor);

    verify(usersKeycloakClient).createAuthUserInfo(USER_ID);
    verify(keycloakService).updateCredentials(userAgent, forwardedFor, updateCredentials, USER_ID);
  }

  @Test
  void updateCredentials_positive_noUserIdInBody() {
    var userAgent = "user-agent-test";
    var forwardedFor = "forwarded-for-test";
    var updateCredentials = updateCredentials().userId(null);

    when(folioExecutionContext.getUserId()).thenReturn(USER_UUID);
    doNothing().when(usersKeycloakClient).createAuthUserInfo(USER_ID);
    doNothing().when(keycloakService).updateCredentials(userAgent, forwardedFor, updateCredentials, USER_ID);

    // The target user is always derived from the authenticated caller's own access token (USER_UUID),
    // never resolved from a client-supplied value, even when the body carries no userId at all.
    assertDoesNotThrow(() -> credentialsService.updateCredentials(updateCredentials, userAgent, forwardedFor));

    verify(usersKeycloakClient).createAuthUserInfo(USER_ID);
    verify(keycloakService).updateCredentials(userAgent, forwardedFor, updateCredentials, USER_ID);
  }

  @Test
  void updateCredentials_negative_noAuthenticatedUserId() {
    var updateCredentials = updateCredentials();
    var userAgent = "user-agent-test";
    var forwardedFor = "forwarded-for-test";

    when(folioExecutionContext.getUserId()).thenReturn(null);

    // Reproduces the fix for the previously-unauthenticated /authn/update: with no verified user id
    // from the access token, the request must be rejected before any Keycloak call is made.
    assertThatThrownBy(() -> credentialsService.updateCredentials(updateCredentials, userAgent, forwardedFor))
      .isInstanceOf(UnauthorizedException.class);

    verifyNoInteractions(usersKeycloakClient);
    verify(keycloakService, never()).updateCredentials(anyString(), anyString(), any(), anyString());
  }

  @Test
  void checkCredentials_positive_credentialsExist() {
    checkCredentials(true);
  }

  @Test
  void checkCredentials_positive_noCredentials() {
    checkCredentials(false);
  }

  @Test
  void checkCredentials_positive_userNotFound() {
    when(keycloakService.checkCredentialExistence(USER_ID))
      .thenThrow(new NotFoundException("User not found"));

    var result = credentialsService.checkCredentialsExistence(USER_ID);

    assertThat(result.getCredentialsExist()).isFalse();
  }

  void checkCredentials(boolean value) {
    var credentialsExistence = new CredentialsExistence().credentialsExist(value);
    when(keycloakService.checkCredentialExistence(USER_ID)).thenReturn(credentialsExistence);
    var result = credentialsService.checkCredentialsExistence(USER_ID);
    assertThat(result).isEqualTo(credentialsExistence);
  }
}
