package pl.vsake.gadacz.net;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CryptoTest {
	private static final HexFormat HEX = HexFormat.of();

	@Test
	void hkdfRfc5869TestCase1() {
		byte[] ikm = HEX.parseHex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b");
		byte[] salt = HEX.parseHex("000102030405060708090a0b0c");
		byte[] info = HEX.parseHex("f0f1f2f3f4f5f6f7f8f9");
		assertEquals("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
				HEX.formatHex(Crypto.hkdf(ikm, salt, info, 42)));
	}

	@Test
	void hkdfRfc5869TestCase3EmptySaltAndInfo() {
		byte[] ikm = HEX.parseHex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b");
		assertEquals("8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8",
				HEX.formatHex(Crypto.hkdf(ikm, new byte[0], new byte[0], 42)));
	}

	@Test
	void x25519Rfc7748Vector() throws Exception {
		// RFC 7748, rozdział 6.1: klucz publiczny Alicji i Boba oraz wspólny sekret
		byte[] alicePub = HEX.parseHex("8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a");
		byte[] bobPub = HEX.parseHex("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f");
		var a = Crypto.publicFromRaw(alicePub);
		var b = Crypto.publicFromRaw(bobPub);
		assertArrayEquals(alicePub, Crypto.rawPublic(a), "kodowanie klucza tam i z powrotem");
		assertArrayEquals(bobPub, Crypto.rawPublic(b));
	}

	@Test
	void knownHashes() {
		assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", Crypto.sha1Hex("abc".getBytes(StandardCharsets.US_ASCII)));
		assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
				HEX.formatHex(Crypto.sha256("abc".getBytes(StandardCharsets.US_ASCII))));
		assertEquals(Crypto.sha1Hex("ab".getBytes(), "c".getBytes()), Crypto.sha1Hex("abc".getBytes()), "części skleja w kolejności");
	}

	@RepeatedTest(20)
	void sharedSecretAgreesBothWays() throws Exception {
		KeyPair a = Crypto.newKeyPair();
		KeyPair b = Crypto.newKeyPair();
		assertArrayEquals(Crypto.sharedSecret(a.getPrivate(), Crypto.publicFromRaw(Crypto.rawPublic(b.getPublic()))),
				Crypto.sharedSecret(b.getPrivate(), Crypto.publicFromRaw(Crypto.rawPublic(a.getPublic()))));
	}

	@Test
	void keysAreUnique() {
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < 200; i++) assertTrue(seen.add(HEX.formatHex(Crypto.rawPublic(Crypto.newKeyPair().getPublic()))));
	}

	@Test
	void zeroPublicKeyRejected() throws Exception {
		KeyPair a = Crypto.newKeyPair();
		assertThrows(GeneralSecurityException.class, () -> Crypto.sharedSecret(a.getPrivate(), Crypto.publicFromRaw(new byte[32])));
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 16, 31, 33, 44, 64})
	void wrongPublicKeyLengthRejected(int len) {
		assertThrows(GeneralSecurityException.class, () -> Crypto.publicFromRaw(new byte[len]));
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 15, 16, 17, 60, 255, 1275, 4000, 65_000})
	void sealOpenRoundTripVariousSizes(int size) {
		byte[] key = new byte[32];
		new Random(size).nextBytes(key);
		byte[] msg = new byte[size];
		new Random(size + 1).nextBytes(msg);
		byte[] aad = {1, 2, 3, 4};
		byte[] ct = Crypto.seal(key, size + 7L, aad, msg);
		assertEquals(size + 16, ct.length, "szyfrogram = wiadomość + 16 bajtów znacznika");
		assertArrayEquals(msg, Crypto.open(key, size + 7L, aad, ct, 0, ct.length));
	}

	@Test
	void randomizedRoundTrips() {
		Random r = new Random(42);
		for (int i = 0; i < 500; i++) {
			byte[] key = new byte[32];
			r.nextBytes(key);
			byte[] msg = new byte[r.nextInt(300)];
			r.nextBytes(msg);
			byte[] aad = new byte[r.nextInt(30)];
			r.nextBytes(aad);
			long c = r.nextLong() & Long.MAX_VALUE;
			byte[] ct = Crypto.seal(key, c, aad, msg);
			assertArrayEquals(msg, Crypto.open(key, c, aad, ct, 0, ct.length));
		}
	}

	@Test
	void openRejectsAnyTampering() {
		byte[] key = new byte[32];
		byte[] aad = {9, 9};
		byte[] ct = Crypto.seal(key, 5, aad, "tajemnica".getBytes());
		for (int i = 0; i < ct.length; i++) {
			byte[] bad = ct.clone();
			bad[i] ^= 0x01;
			assertNull(Crypto.open(key, 5, aad, bad, 0, bad.length), "zmieniony bajt " + i);
		}
		assertNull(Crypto.open(key, 6, aad, ct, 0, ct.length), "zły licznik");
		assertNull(Crypto.open(key, 5, new byte[] {9, 8}, ct, 0, ct.length), "zły nagłówek (AAD)");
		byte[] other = key.clone();
		other[0] = 1;
		assertNull(Crypto.open(other, 5, aad, ct, 0, ct.length), "zły klucz");
		assertNull(Crypto.open(key, 5, aad, ct, 0, ct.length - 1), "ucięty");
		assertNull(Crypto.open(key, 5, aad, new byte[3], 0, 3), "za krótki");
	}

	@Test
	void openWithOffset() {
		byte[] key = new byte[32];
		byte[] ct = Crypto.seal(key, 1, new byte[0], "x".getBytes());
		byte[] padded = new byte[ct.length + 10];
		System.arraycopy(ct, 0, padded, 7, ct.length);
		assertArrayEquals("x".getBytes(), Crypto.open(key, 1, new byte[0], padded, 7, ct.length));
	}

	@Test
	void directionKeysDifferForEverything() throws Exception {
		byte[] shared = new byte[32];
		byte[] p1 = new byte[32];
		byte[] p2 = new byte[32];
		p2[0] = 1;
		Set<String> keys = new HashSet<>();
		keys.add(HEX.formatHex(Crypto.directionKey(shared, 1, 2, p1, p2)));
		keys.add(HEX.formatHex(Crypto.directionKey(shared, 2, 1, p1, p2)));
		keys.add(HEX.formatHex(Crypto.directionKey(shared, 1, 3, p1, p2)));
		keys.add(HEX.formatHex(Crypto.directionKey(shared, 1, 2, p2, p1)));
		shared[5] = 1;
		keys.add(HEX.formatHex(Crypto.directionKey(shared, 1, 2, p1, p2)));
		assertEquals(5, keys.size());
		assertEquals(32, Crypto.directionKey(shared, 1, 2, p1, p2).length);
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 31, 32, 33, 64, 100})
	void hkdfLengths(int len) {
		assertEquals(len, Crypto.hkdf(new byte[10], new byte[0], new byte[0], len).length);
	}
}
