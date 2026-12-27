package de.witchcafe.i18n;

/**
 * An error for the user. The message is created when it is read, so it has the language of the UI that
 * shows it, even if the error comes from a background thread.
 */
public class TextException extends RuntimeException {

	private final String key;
	private final transient Object[] args;

	public TextException(String key, Object... args) {
		super(key);
		this.key = key;
		this.args = args;
	}

	@Override
	public String getMessage() {
		return Texts.t(key, args == null ? new Object[0] : args);
	}
}
