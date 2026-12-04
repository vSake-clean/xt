package pl.vsake.gadacz.net;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;

/**
 * STUN (RFC 5389): pytamy darmowy publiczny serwer "jaki mam adres w internecie?".
 * Potrzebne, żeby gracze za routerami mogli połączyć się bezpośrednio.
 */
public final class Stun {
	public static final int MAGIC = 0x2112A442;

	private Stun() {}

	public static byte[] bindingRequest(byte[] txId) {
		ByteBuffer b = ByteBuffer.allocate(20);
		b.putShort((short) 0x0001).putShort((short) 0).putInt(MAGIC).put(txId, 0, 12);
		return b.array();
	}

	/** Czy datagram wygląda na odpowiedź STUN. */
	public static boolean isStun(byte[] d, int len) {
		return len >= 20 && (d[0] & 0xC0) == 0 && ByteBuffer.wrap(d, 4, 4).getInt() == MAGIC;
	}

	/** Wyciąga publiczny adres z odpowiedzi STUN albo zwraca null. */
	public static InetSocketAddress parseResponse(byte[] d, int len, byte[] expectedTx) {
		if (!isStun(d, len)) return null;
		ByteBuffer b = ByteBuffer.wrap(d, 0, len);
		int type = b.getShort() & 0xFFFF;
		int msgLen = b.getShort() & 0xFFFF;
		b.getInt();
		byte[] tx = new byte[12];
		b.get(tx);
		if (type != 0x0101 || 20 + msgLen > len) return null;
		if (expectedTx != null && !java.util.Arrays.equals(tx, expectedTx)) return null;
		InetSocketAddress fallback = null;
		while (b.remaining() >= 4) {
			int at = b.getShort() & 0xFFFF;
			int al = b.getShort() & 0xFFFF;
			if (al > b.remaining()) return null;
			int start = b.position();
			if ((at == 0x0020 || at == 0x0001) && al >= 8) {
				b.get();
				int family = b.get() & 0xFF;
				int port = b.getShort() & 0xFFFF;
				byte[] addr = new byte[family == 0x02 ? 16 : 4];
				if (al < 4 + addr.length) return null;
				b.get(addr);
				if (at == 0x0020) {
					port ^= MAGIC >>> 16;
					byte[] key = ByteBuffer.allocate(16).putInt(MAGIC).put(tx).array();
					for (int i = 0; i < addr.length; i++) addr[i] ^= key[i];
				}
				try {
					InetSocketAddress a = new InetSocketAddress(InetAddress.getByAddress(addr), port);
					if (at == 0x0020) return a;
					fallback = a;
				} catch (UnknownHostException e) {
					return null;
				}
			}
			int next = start + ((al + 3) & ~3);
			if (next > b.limit()) break;
			b.position(next);
		}
		return fallback;
	}
}
