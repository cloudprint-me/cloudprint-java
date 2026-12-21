# Developer Platform

Create an Application in the [Developer Portal](https://developer.cloudprint.me), register the exact redirect URI and upload an RSA public key of at least 2048 bits. See [Developer.java](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/src/main/java/Developer.java) for usage, consent, identity checks and managed accounts. Read the [Developer Platform guide](https://cloudprint.me/docs/developer-platform/) and [Managed Accounts guide](https://cloudprint.me/docs/developer-platform/managed-accounts/).

For a local key, use `sdk.application(clientId, keyId, privateKey)`. For a KMS or HSM, use `sdk.application(clientId, keyId, publicKey, signer)` with the registered `RSAPublicKey` and an `Rs256Signer`. Sign the supplied bytes with SHA-256 and RSA PKCS#1 v1.5 and return the raw signature bytes. The SDK invokes the signer on a separate virtual thread. Pass the necessary credentials explicitly, set a provider deadline and propagate interruption. The SDK sets the audience, a fresh JWT ID and a 120-second expiry, then verifies each external signature before sending it. Keep signing keys and provider credentials on your server.

## Customer-owned accounts

Generate a fresh `Callbacks.newState()`, bind it to the signed-in customer, intended operation and browser session, then redirect to the consent URL. Accept the callback only at the registered endpoint. Atomically consume the stored state once. The helper checks state in constant time and accepts installed, permissions updated or cancelled. Verify identity before saving the installation ID. On subsequent requests resolve it from your trusted tenant mapping.

## Managed Accounts

Persist the exact request including stable external customer ID, random state, return URI, permissions and key. Provisioning also issues an invitation. Save `relationshipId` for administration, `installationId` for printing and `agentEnrollmentId` for this attempt. Open the complete `agentOnboardingUrl` including its fragment. Never log, cache, proxy or rebuild it. Apply `Cache-Control: private, no-store` when returning it. Reads omit the secret. An exact replay recovers a lost creation response.

For another computer, use `accounts.invitations(relationshipId).create(onboarding, key, name, replacesEnrollmentId)` with fresh state and a fresh key. Pass a previous enrollment ID only when replacing an unused invitation. Keep `result`, `state` and `agent_id` out of the return URI. Verify the callback at the registered endpoint and check the exact invitation. Expiry returns null. A connected agent can have zero printers. Refresh the managed agent list and printer status before selecting a device. For managed printing use `app.installation(account, grants)` to check both IDs on token issuance.
