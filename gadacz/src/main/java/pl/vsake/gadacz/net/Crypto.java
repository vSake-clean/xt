package pl.vsake.gadacz.net;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Szyfrowanie end-to-end: X25519 (uzgodnienie klucza) + HKDF-SHA256 + AES-256-GCM.
 * Publiczne serwery pośredniczące widzą tylko zaszyfrowane bajty.
 */
public final class Crypto {
	private static final byte[] X509_PREFIX = HexFormat.of().parseHex("302a300506032b656e032100");
	public static final SecureRandom RANDOM = new SecureRandom();

	private Crypto() {}

	public static KeyPair newKeyPair() {
		try {
			return KeyPairGenerator.getInstance("X25519").generateKeyPair();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Surowe 32 bajty klucza publicznego. */
	public static byte[] rawPublic(PublicKey key) {
		byte[] enc = key.getEncoded();
		return Arrays.copyOfRange(enc, enc.length - 32, enc.length);
	}

	public static PublicKey publicFromRaw(byte[] raw) throws GeneralSecurityException {
		if (raw.length != 32) throw new GeneralSecurityException("zły klucz");
		byte[] enc = new byte[X509_PREFIX.length + 32];
		System.arraycopy(X509_PREFIX, 0, enc, 0, X509_PREFIX.length);
		System.arraycopy(raw, 0, enc, X509_PREFIX.length, 32);
		return KeyFactory.getInstance("X25519").generatePublic(new X509EncodedKeySpec(enc));
	}

	public static byte[] sharedSecret(PrivateKey mine, PublicKey theirs) throws GeneralSecurityException {
		KeyAgreement ka = KeyAgreement.getInstance("XDH");
		ka.init(mine);
		ka.doPhase(theirs, true);
		byte[] s = ka.generateSecret();
		if (new BigInteger(1, s).signum() == 0) throw new GeneralSecurityException("słaby klucz");
		return s;
	}

	public static byte[] hkdf(byte[] ikm, byte[] salt, byte[] info, int len) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(salt.length == 0 ? new byte[32] : salt, "HmacSHA256"));
			byte[] prk = mac.doFinal(ikm);
			mac.init(new SecretKeySpec(prk, "HmacSHA256"));
			byte[] out = new byte[len];
			byte[] t = new byte[0];
			int pos = 0;
			for (int i = 1; pos < len; i++) {
				mac.update(t);
				mac.update(info);
				mac.update((byte) i);
				t = mac.doFinal();
				int n = Math.min(t.length, len - pos);
				System.arraycopy(t, 0, out, pos, n);
				pos += n;
			}
			return out;
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Klucz kierunkowy: od nadawcy do odbiorcy (każdy kierunek ma inny klucz). */
	public static byte[] directionKey(byte[] shared, long fromSession, long toSession, byte[] fromPub, byte[] toPub) {
		ByteBuffer info = ByteBuffer.allocate(9 + 16 + 64);
		info.put("gadacz-v1".getBytes());
		info.putLong(fromSession).putLong(toSession).put(fromPub).put(toPub);
		return hkdf(shared, new byte[0], info.array(), 32);
	}

	public static byte[] seal(byte[] key, long counter, byte[] aad, byte[] plain) {
		try {
			Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
			c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce(counter)));
			c.updateAAD(aad);
			return c.doFinal(plain);
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Zwraca null, jeśli pakiet jest podrobiony lub uszkodzony. */
	public static byte[] open(byte[] key, long counter, byte[] aad, byte[] data, int off, int len) {
		try {
			Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
			c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce(counter)));
			c.updateAAD(aad);
			return c.doFinal(data, off, len);
		} catch (GeneralSecurityException e) {
			return null;
		}
	}

	private static byte[] nonce(long counter) {
		return ByteBuffer.allocate(12).putInt(0x47414443).putLong(counter).array();
	}

	public static String sha1Hex(byte[]... parts) {
		return HexFormat.of().formatHex(digest("SHA-1", parts));
	}

	public static byte[] sha256(byte[]... parts) {
		return digest("SHA-256", parts);
	}

	private static byte[] digest(String alg, byte[]... parts) {
		try {
			MessageDigest md = MessageDigest.getInstance(alg);
			for (byte[] p : parts) md.update(p);
			return md.digest();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}
}
