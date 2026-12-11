package net.treasureclient.plugin;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Writes and reads the simple message format Treasure Client uses (Minecraft VarInts and strings). */
final class Wire {

	private byte[] buf = new byte[512];
	private int len;

	int size() {
		return len;
	}

	byte[] bytes() {
		return Arrays.copyOf(buf, len);
	}

	private void room(int n) {
		if (len + n > buf.length) {
			buf = Arrays.copyOf(buf, Math.max(buf.length * 2, len + n));
		}
	}

	Wire u8(int v) {
		room(1);
		buf[len++] = (byte) v;
		return this;
	}

	Wire i32(int v) {
		room(4);
		buf[len++] = (byte) (v >>> 24);
		buf[len++] = (byte) (v >>> 16);
		buf[len++] = (byte) (v >>> 8);
		buf[len++] = (byte) v;
		return this;
	}

	Wire varInt(int v) {
		room(5);
		while ((v & ~0x7F) != 0) {
			buf[len++] = (byte) ((v & 0x7F) | 0x80);
			v >>>= 7;
		}
		buf[len++] = (byte) v;
		return this;
	}

	Wire append(Wire other) {
		room(other.len);
		System.arraycopy(other.buf, 0, buf, len, other.len);
		len += other.len;
		return this;
	}

	Wire raw(byte[] b) {
		return raw(b, 0, b.length);
	}

	Wire raw(byte[] b, int off, int n) {
		room(n);
		System.arraycopy(b, off, buf, len, n);
		len += n;
		return this;
	}

	Wire str(String s) {
		byte[] b = s.getBytes(StandardCharsets.UTF_8);
		varInt(b.length);
		room(b.length);
		System.arraycopy(b, 0, buf, len, b.length);
		len += b.length;
		return this;
	}

	/** Reads a message the client sent. Throws on anything malformed. */
	static final class Reader {
		private final byte[] b;
		private int pos;

		Reader(byte[] b) {
			this.b = b;
		}

		int u8() {
			if (pos >= b.length) throw new IllegalArgumentException("short message");
			return b[pos++] & 0xFF;
		}

		boolean hasMore() {
			return pos < b.length;
		}

		boolean bool() {
			return u8() != 0;
		}

		int varInt() {
			int v = 0;
			for (int shift = 0; shift < 35; shift += 7) {
				int k = u8();
				v |= (k & 0x7F) << shift;
				if ((k & 0x80) == 0) return v;
			}
			throw new IllegalArgumentException("VarInt too long");
		}

		String str(int max) {
			int n = varInt();
			if (n < 0 || n > max * 4 || pos + n > b.length) throw new IllegalArgumentException("bad string");
			String s = new String(b, pos, n, StandardCharsets.UTF_8);
			pos += n;
			return s;
		}
	}
}
