package org.folio.login.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.folio.login.support.TestConstants.USERNAME;
import static org.folio.login.support.TestConstants.USER_ID;
import static org.folio.login.support.TestConstants.USER_UUID;
import static org.folio.login.support.TestValues.loginCredentials;
import static org.folio.login.support.TestValues.updateCredentials;
import static org.folio.login.support.TestValues.user;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.folio.login.domain.dto.CredentialsExistence;
import org.folio.login.exception.UnauthorizedException;
import org.folio.login.integration.users.UserService;
import org.folio.login.integration.users.UsersKeycloakClient;
import org.folio.spring.FolioExecutionContext;
import org.folio.spring.exception.NotFoundException;
import org.folio.test.types.UnitTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@UnitTest
@ExtendWith(MockitoExtension.class)
class CredentialsServiceTest {

  private static final String TOKEN = "access-token";

  @Mock private KeycloakService keycloakService;
  @Mock private UsersKeycloakClient usersKeycloakClient;
  @Mock private UserService userService;
  @Mock private FolioExecutionContext folioExecutionContext;
  @InjectMocks private CredentialsService credentialsService;

  @Test
  void createCredentials_positive() {
    doNothing().when(usersKeycloakClient).createAuthUserInfo(loginCredentials().getUserId());
    doNothing().when(keycloakService).createAuthCredentials(loginCredentials());
    when(folioExecutionContext.getUserId()).thenReturn(USER_UUID);
    credentialsService.createAuthCredentials(loginCredentials());
    verify(keycloakService).createAuthCredentials(loginCredentials());
  }

  @Test
  void createCredentials_positive_nullActorUserId() {
    doNothing().when(usersKeycloakClient).createAuthUserInfo(loginCredentials().getUserId());
    doNothing().when(keycloakService).createAuthCredentials(loginCredentials());
    when(folioExecutionContext.getUserId()).thenReturn(null);

    assertDoesNotThrow(() -> credentialsService.createAuthCredentials(loginCredentials()));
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

    doNothing().when(usersKeycloakClient).createAuthUserInfo(updateCredentials.getUserId());
    doNothing().when(keycloakService).updateCredentials(userAgent, forwardedFor, updateCredentials);
    when(folioExecutionContext.getToken()).thenReturn(TOKEN);
    when(folioExecutionContext.getUserId()).thenReturn(USER_UUID);

    credentialsService.updateCredentials(updateCredentials, userAgent, forwardedFor);

    verify(usersKeycloakClient).createAuthUserInfo(updateCredentials.getUserId());
    verify(keycloakService).updateCredentials(userAgent, forwardedFor, updateCredentials);
  }

  @Test
  void updateCredentials_positive_noUserId() {
    var userAgent = "user-agent-test";
    var forwardedFor = "forwarded-for-test";

    when(userService.getUserByUsername(USERNAME)).thenReturn(user());
    doNothing().when(usersKeycloakClient).createAuthUserInfo(USER_ID);
    doNothing().when(keycloakService).updateCredentials(userAgent, forwardedFor, updateCredentials());
    when(folioExecutionContext.getToken()).thenReturn(TOKEN);
    when(folioExecutionContext.getUserId()).thenReturn(USER_UUID);

    credentialsService.updateCredentials(updateCredentials().userId(null), userAgent, forwardedFor);

    verify(usersKeycloakClient).createAuthUserInfo(USER_ID);
    verify(keycloakService).updateCredentials(userAgent, forwardedFor, updateCredentials());
  }

  @Test
  void updateCredentials_positive_nullActorUserId() {
    var updateCredentials = updateCredentials();
    var userAgent = "user-agent-test";
    var forwardedFor = "forwarded-for-test";

    doNothing().when(usersKeycloakClient).createAuthUserInfo(updateCredentials.getUserId());
    doNothing().when(keycloakService).updateCredentials(userAgent, forwardedFor, updateCredentials);
    when(folioExecutionContext.getToken()).thenReturn(TOKEN);
    when(folioExecutionContext.getUserId()).thenReturn(null);

    assertDoesNotThrow(() -> credentialsService.updateCredentials(updateCredentials, userAgent, forwardedFor));
    verify(keycloakService).updateCredentials(userAgent, forwardedFor, updateCredentials);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" "})
  void updateCredentials_negative_missingToken(String token) {
    var updateCredentials = updateCredentials();
    when(folioExecutionContext.getToken()).thenReturn(token);

    assertThatThrownBy(() -> credentialsService.updateCredentials(updateCredentials, "user-agent", "forwarded-for"))
      .isInstanceOf(UnauthorizedException.class)
      .hasMessage("Access token is required to update credentials");

    verifyNoInteractions(userService, usersKeycloakClient, keycloakService);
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
