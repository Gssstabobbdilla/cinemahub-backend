package com.cinemahub.cinemahub.lambda.shared;

import java.util.Map;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminListGroupsForUserRequest;

public final class CognitoClaims {
  private static final CognitoIdentityProviderClient COGNITO = CognitoIdentityProviderClient.create();

  private CognitoClaims() {}

  public static String verifiedEmail(Map<?, ?> claims) {
    if (claims == null || !"true".equalsIgnoreCase(stringClaim(claims.get("email_verified")))) return null;
    String email = stringClaim(claims.get("email"));
    return email == null || email.isBlank() ? null : email;
  }

  public static boolean isAdmin(Map<String, Object> event) {
    Object requestContextValue = event == null ? null : event.get("requestContext");
    if (!(requestContextValue instanceof Map<?, ?> requestContext)) return false;
    Object authorizerValue = requestContext.get("authorizer");
    if (!(authorizerValue instanceof Map<?, ?> authorizer)) return false;
    Object jwtValue = authorizer.get("jwt");
    if (!(jwtValue instanceof Map<?, ?> jwt)) return false;
    Object claimsValue = jwt.get("claims");
    if (!(claimsValue instanceof Map<?, ?> claims)) return false;

    String poolId = System.getenv("COGNITO_USER_POOL_ID");
    Object usernameValue = claims.get("cognito:username");
    String username = usernameValue == null ? null : usernameValue.toString();
    if (poolId == null || poolId.isBlank() || username == null || username.isBlank()) return false;

    try {
      return COGNITO.adminListGroupsForUser(AdminListGroupsForUserRequest.builder()
          .userPoolId(poolId)
          .username(username)
          .build())
          .groups()
          .stream()
          .anyMatch(group -> "ADMIN".equalsIgnoreCase(group.groupName()));
    } catch (RuntimeException e) {
      System.err.println("No se pudo verificar el grupo administrativo en Cognito: "
          + e.getClass().getSimpleName());
      return false;
    }
  }

  private static String stringClaim(Object value) {
    return value == null ? null : value.toString();
  }
}
