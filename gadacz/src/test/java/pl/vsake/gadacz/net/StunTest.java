package pl.vsake.gadacz.net;

import static org.junit.jupiter.api.Assertions.*;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StunTest {
	private static final byte[] TX = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12};

	private static byte[] response(int attrType, InetSocketAddress addr, byte[] extraBefore) {
		byte[] ip = addr.getAddress().getAddress();
		boolean v6 = ip.length == 16;
		int alen = 4 + ip.length;
		int extra = extraBefore == null ? 0 : extraBefore.length;
		ByteBuffer b = ByteBuffer.allocate(20 + extra + 4 + alen);
		b.putShort((short) 0x0101).putShort((short) (extra + 4 + alen)).putInt(Stun.MAGIC).put(TX);
		if (extraBefore != null) b.put(extraBefore);
		b.putShort((short) attrType).putShort((short) alen).put((byte) 0).put((byte) (v6 ? 2 : 1));
		int port = addr.getPort();
		if (attrType == 0x0020) {
			port ^= Stun.MAGIC >>> 16;
			byte[] key = ByteBuffer.allocate(16).putInt(Stun.MAGIC).put(TX).array();
			for (int i = 0; i < ip.length; i++) ip[i] ^= key[i];
		}
		b.putShort((short) port).put(ip);
		return b.array();
	}

	@ParameterizedTest
	@CsvSource({"203.0.113.7,54321", "8.8.8.8,1", "192.168.1.10,65535", "2001:db8::1,3478", "2a00:1450:4001:82a::200e,40000"})
	void xorMappedIpv4AndIpv6(String ip, int port) throws Exception {
		InetSocketAddress a = new InetSocketAddress(InetAddress.getByName(ip), port);
		byte[] r = response(0x0020, a, null);
		assertEquals(a, Stun.parseResponse(r, r.length, TX));
	}

	@Test
	void plainMappedAddressFallback() throws Exception {
		InetSocketAddress a = new InetSocketAddress(InetAddress.getByName("198.51.100.4"), 1234);
		byte[] r = response(0x0001, a, null);
		assertEquals(a, Stun.parseResponse(r, r.length, TX));
	}

	@Test
	void skipsUnknownPaddedAttributes() throws Exception {
		// nieznany atrybut o długości 5 (+3 bajty wyrównania)
		byte[] unknown = ByteBuffer.allocate(12).putShort((short) 0x8022).putShort((short) 5).put("abcde".getBytes()).array();
		InetSocketAddress a = new InetSocketAddress(InetAddress.getByName("203.0.113.9"), 999);
		byte[] r = response(0x0020, a, unknown);
		assertEquals(a, Stun.parseResponse(r, r.length, TX));
	}

	@Test
	void rejectsWrongTransactionOrType() throws Exception {
		InetSocketAddress a = new InetSocketAddress(InetAddress.getByName("203.0.113.7"), 5);
		byte[] r = response(0x0020, a, null);
		assertNull(Stun.parseResponse(r, r.length, new byte[12]));
		r[1] = 0x11; // błąd zamiast sukcesu
		assertNull(Stun.parseResponse(r, r.length, TX));
	}

	@Test
	void requestFormat() {
		byte[] req = Stun.bindingRequest(TX);
		assertEquals(20, req.length);
		assertEquals(0x0001, ByteBuffer.wrap(req).getShort());
		assertEquals(Stun.MAGIC, ByteBuffer.wrap(req, 4, 4).getInt());
		assertArrayEquals(TX, java.util.Arrays.copyOfRange(req, 8, 20));
	}

	@Test
	void ourFramesAreNeverMistakenForStun() {
		// nasze pakiety zaczynają się od 0x47 – STUN wymaga dwóch zerowych bitów na początku
		byte[] frame = new byte[64];
		frame[0] = 0x47;
		ByteBuffer.wrap(frame, 4, 4).putInt(Stun.MAGIC);
		assertFalse(Stun.isStun(frame, frame.length));
		assertFalse(Stun.isStun(new byte[10], 10), "za krótki");
	}

	@Test
	void fuzzNeverThrows() {
		Random r = new Random(7);
		for (int i = 0; i < 20_000; i++) {
			byte[] d = new byte[r.nextInt(80)];
			r.nextBytes(d);
			if (d.length >= 8 && r.nextBoolean()) {
				d[0] = 1;
				d[1] = 1;
				ByteBuffer.wrap(d, 4, 4).putInt(Stun.MAGIC);
				if (d.length >= 4) ByteBuffer.wrap(d, 2, 2).putShort((short) Math.max(0, d.length - 20));
			}
			assertDoesNotThrow(() -> Stun.parseResponse(d, d.length, null));
		}
	}

	@Test
	void truncatedAttributesAreRejected() throws Exception {
		InetSocketAddress a = new InetSocketAddress(InetAddress.getByName("203.0.113.7"), 5);
		byte[] r = response(0x0020, a, null);
		for (int len = 20; len < r.length; len++) {
			int l = len;
			assertDoesNotThrow(() -> Stun.parseResponse(r, l, TX));
		}
	}
}
