package me.cloudprint;

/**
 * An external signing operation, for example a remote KMS or HSM. The SDK invokes it on a separate
 * virtual thread per assertion. Implementations must be thread-safe
 * and enforce their own deadline. Never log the input, response or key material.
 */
@FunctionalInterface
public interface Rs256Signer {
    /**
     * Sign the supplied ASCII JWT signing input with SHA-256 and RSA PKCS#1 v1.5.
     * Return raw signature bytes. The SDK builds and encodes the JWT.
     *
     * @throws Exception on failure, including interruption
     */
    byte[] sign(byte[] input) throws Exception;
}
