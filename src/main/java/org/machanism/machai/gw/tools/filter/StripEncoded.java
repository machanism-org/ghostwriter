package org.machanism.machai.gw.tools.filter;

import java.util.regex.Pattern;

/** Removes binary and encoded data from text to reduce AI token usage. */
public class StripEncoded implements FileDataFilter {

	/** Base64 payload of a data URI, including short ones. */
	private static final Pattern DATA_URI = Pattern.compile(
			"(data:[\\w.+/-]*(?:;[\\w-]+=[\\w.-]+)*;base64,)[A-Za-z0-9+/]{16,}+={0,2}+");

	/** Long unbroken run of Base64, Base64URL or hex characters. */
	private static final Pattern BLOB = Pattern.compile("[A-Za-z0-9+/_-]{200,}+={0,2}+");

	/**
	 * Line-wrapped Base64 (MIME, PEM): three or more full lines plus an optional
	 * tail.
	 */
	private static final Pattern WRAPPED = Pattern.compile(
			"(?m)(?:^[ \\t]*+[A-Za-z0-9+/]{60,}+={0,2}+[ \\t]*+\\r?\\n){3,}+"
					+ "(?:[ \\t]*+[A-Za-z0-9+/]++={0,2}+[ \\t]*+$)?+");

	/**
	 * Comma-separated hex chunks, usually one per line, such as embedded image
	 * data.
	 */
	private static final Pattern HEX_LIST = Pattern.compile(
			"0x[0-9A-Fa-f]{32,}+(?:\\s*+,\\s*+0x[0-9A-Fa-f]++){2,}+(?:\\s*+,)?+");

	/** Runs of escaped bytes, such as \\x89\\x50 or \\u0000. */
	private static final Pattern ESCAPED = Pattern.compile(
			"(?:\\\\(?:x[0-9A-Fa-f]{2}|u00[0-9A-Fa-f]{2})){16,}+");

	/** Raw control characters (except tab, LF, FF, CR) and decoding failures. */
	private static final Pattern CONTROL = Pattern.compile(
			"[\\x00-\\x08\\x0B\\x0E-\\x1F\\x7F\\uFFFD]++");

	@Override
	public String filter(String text) {
		if (text == null || text.isEmpty()) {
			return text;
		}
		String result = DATA_URI.matcher(text).replaceAll("$1[binary removed]");
		result = WRAPPED.matcher(result).replaceAll("[binary removed]\n");
		result = HEX_LIST.matcher(result).replaceAll("[binary removed]");
		result = BLOB.matcher(result).replaceAll("[binary removed]");
		result = ESCAPED.matcher(result).replaceAll("[binary removed]");
		return CONTROL.matcher(result).replaceAll("");
	}

	@Override
	public String getFilterName() {
		return "strip_encoded";
	}
}
