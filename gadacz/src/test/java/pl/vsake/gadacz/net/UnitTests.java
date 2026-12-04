package pl.vsake.gadacz.net;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jaredmdobson.concentus.OpusApplication;
import io.github.jaredmdobson.concentus.OpusDecoder;
import io.github.jaredmdobson.concentus.OpusEncoder;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.security.KeyPair;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pl.vsake.gadacz.audio.JitterBuffer;
import pl.vsake.gadacz.audio.Spatial;

class UnitTests {
	@Test
	void x25519AndAesGcmRoundTrip() throws Exception {
		KeyPair a = Crypto.newKeyPair();
		KeyPair b = Crypto.newKeyPair();
		byte[] ra = Crypto.rawPublic(a.getPublic());
		byte[] rb = Crypto.rawPublic(b.getPublic());
		byte[] s1 = Crypto.sharedSecret(a.getPrivate(), Crypto.publicFromRaw(rb));
		byte[] s2 = Crypto.sharedSecret(b.getPrivate(), Crypto.publicFromRaw(ra));
		assertArrayEquals(s1, s2);
		byte[] kab = Crypto.directionKey(s1, 1, 2, ra, rb);
		byte[] kba = Crypto.directionKey(s2, 2, 1, rb, ra);
		assertFalse(java.util.Arrays.equals(kab, kba), "każdy kierunek ma osobny klucz");
		byte[] aad = {1, 2, 3};
		byte[] ct = Crypto.seal(kab, 7, aad, "cześć".getBytes());
		assertArrayEquals("cześć".getBytes(), Crypto.open(Crypto.directionKey(s2, 1, 2, ra, rb), 7, aad, ct, 0, ct.length));
		ct[0] ^= 1;
		assertNull(Crypto.open(kab, 7, aad, ct, 0, ct.length), "podrobiony pakiet odrzucony");
	}

	@Test
	void replayWindow() {
		Peer p = new Peer(UUID.randomUUID(), "x", 1, new byte[32], new byte[32], new byte[32], "t");
		assertTrue(p.acceptCounter(5));
		assertFalse(p.acceptCounter(5), "duplikat (np. ta sama ramka przez UDP i broker)");
		assertTrue(p.acceptCounter(3), "spóźniony, ale nowy");
		assertTrue(p.acceptCounter(100));
		assertFalse(p.acceptCounter(20), "za stary");
	}

	@Test
	void stunXorMappedAddress() throws Exception {
		byte[] tx = new byte[12];
		for (int i = 0; i < 12; i++) tx[i] = (byte) i;
		InetSocketAddress real = new InetSocketAddress(InetAddress.getByName("203.0.113.7"), 54321);
		ByteBuffer b = ByteBuffer.allocate(32);
		b.putShort((short) 0x0101).putShort((short) 12).putInt(Stun.MAGIC).put(tx);
		b.putShort((short) 0x0020).putShort((short) 8).put((byte) 0).put((byte) 1);
		b.putShort((short) (real.getPort() ^ (Stun.MAGIC >>> 16)));
		byte[] ip = real.getAddress().getAddress();
		byte[] cookie = ByteBuffer.allocate(4).putInt(Stun.MAGIC).array();
		for (int i = 0; i < 4; i++) b.put((byte) (ip[i] ^ cookie[i]));
		assertEquals(real, Stun.parseResponse(b.array(), 32, tx));
		assertNull(Stun.parseResponse(b.array(), 32, new byte[12]), "obca transakcja");
		assertEquals(20, Stun.bindingRequest(tx).length);
	}

	@Test
	void jitterBufferReordersAndConceals() {
		JitterBuffer j = new JitterBuffer();
		assertNull(j.poll());
		j.push(2, new byte[] {2});
		j.push(1, new byte[] {1});
		j.push(4, new byte[] {4});
		assertArrayEquals(new byte[] {1}, j.poll());
		assertArrayEquals(new byte[] {2}, j.poll());
		assertTrue(j.poll() == JitterBuffer.LOST, "brak ramki 3 → dorabiamy");
		assertArrayEquals(new byte[] {4}, j.poll());
		assertTrue(j.poll() == JitterBuffer.LOST);
		assertTrue(j.poll() == JitterBuffer.LOST);
		assertNull(j.poll());
	}

	@Test
	void spatialLeftRight() {
		float[] lr = new float[2];
		// patrzymy na południe (+Z); po prawej ręce jest zachód (-X)
		assertTrue(Spatial.proximity(-10, 0, 0, 0, 32, lr));
		assertTrue(lr[1] > lr[0] * 3, "mówiący po prawej → głośniej w prawym uchu");
		assertTrue(Spatial.proximity(10, 0, 0, 0, 32, lr));
		assertTrue(lr[0] > lr[1] * 3, "po lewej → lewe ucho");
		float[] near = new float[2];
		Spatial.proximity(0, 0, 2, 0, 32, near);
		Spatial.proximity(0, 0, 20, 0, 32, lr);
		assertTrue(near[0] > lr[0], "bliżej = głośniej");
		assertFalse(Spatial.proximity(0, 0, 40, 0, 32, lr), "poza zasięgiem");
	}

	@Test
	void opusPureJavaWorks() throws Exception {
		OpusEncoder enc = new OpusEncoder(48000, 1, OpusApplication.OPUS_APPLICATION_VOIP);
		enc.setBitrate(24000);
		OpusDecoder dec = new OpusDecoder(48000, 1);
		short[] pcm = new short[960];
		for (int i = 0; i < pcm.length; i++) pcm[i] = (short) (8000 * Math.sin(i * 2 * Math.PI * 440 / 48000));
		byte[] out = new byte[1275];
		int len = enc.encode(pcm, 0, 960, out, 0, out.length);
		assertTrue(len > 0 && len < 200, "24 kb/s ≈ 60 bajtów na ramkę, było " + len);
		short[] back = new short[960];
		assertEquals(960, dec.decode(out, 0, len, back, 0, 960, false));
		assertNotNull(back);
	}
}
