package org.machanism.machai.gw.tools;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.lang3.SystemUtils;
import org.machanism.macha.core.commons.configurator.Configurator;
import org.machanism.machai.gw.processor.ActProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/*@guidance: >>> ${guidances}/def-class-javadoc.md */
/**
 * Loads operating-system-specific command deny-list rules and checks command
 * strings against them.
 *
 * <p>
 * Rules are loaded once during construction from a classpath resource selected
 * for the current operating system. The {@code ft.command.denylist}
 * configuration property, when present, replaces the resource contents except
 * where it contains {@link ActProcessor#SUPER_VALUE_PLACEHOLDER}; each
 * occurrence of that placeholder is then replaced with the resource contents.
 * Non-empty, non-comment rule lines use one of these formats:
 * </p>
 * <ul>
 * <li>{@code REGEX:...} — a Java regular expression matched anywhere in the
 * command string</li>
 * <li>{@code KEYWORD:...} — a substring searched without regard to case</li>
 * </ul>
 *
 * <p>
 * This class provides a best-effort heuristic, not a complete shell parser or
 * a substitute for an allow-list and other host security controls. Reuse an
 * instance to check multiple commands against the same loaded rules.
 * </p>
 *
 * @author Viktor Tovstyi
 */
public class CommandSecurityChecker {
	/**
	 * Name of the configuration property that overrides the loaded deny-list,
	 * with {@link ActProcessor#SUPER_VALUE_PLACEHOLDER} allowing the default rules
	 * to be inserted into the configured value.
	 */
	private static final String DENYLIST_PROP_NAME = "ft.command.denylist";

	/** Logger used to report deny-list resource loading diagnostics. */
	private static final Logger logger = LoggerFactory.getLogger(CommandSecurityChecker.class);

	/**
	 * Compiled regular-expression rules, checked in the order they were loaded;
	 * a matching rule causes the command to be denied.
	 */
	private final List<Pattern> denyPatterns = new ArrayList<>();
	/**
	 * Keyword rules, checked in the order they were loaded using case-insensitive
	 * substring matching; a matching keyword causes the command to be denied.
	 */
	private final List<String> denyKeywords = new ArrayList<>();

	/**
	 * Creates a new checker and loads deny-list rules from an operating-system
	 * specific classpath resource.
	 *
	 * <p>
	 * The following resources are expected to exist on the classpath:
	 * </p>
	 * <ul>
	 * <li>{@code denylist/windows.txt} when running on Windows</li>
	 * <li>{@code denylist/unix.txt} when running on a Unix-like OS</li>
	 * </ul>
	 *
	 * <p>
	 * In addition, the host may provide {@link #DENYLIST_PROP_NAME} to extend or
	 * override the default deny-list.
	 * </p>
	 *
	 * @param configurator configurator used to optionally extend the deny-list;
	 *                     must not be {@code null}
	 * @throws IOException              if the selected resource cannot be found or
	 *                                  read
	 * @throws IllegalArgumentException if no deny-list is defined for the current
	 *                                  operating system
	 * @throws java.util.regex.PatternSyntaxException if the selected deny-list
	 *                                                contains an invalid regular
	 *                                                expression rule
	 * @throws NullPointerException     if {@code configurator} is {@code null}
	 */
	public CommandSecurityChecker(Configurator configurator) throws IOException {
		Objects.requireNonNull(configurator, "configurator must not be null");
	    String resourcePath;
	    if (SystemUtils.IS_OS_WINDOWS) {
	        resourcePath = "denylist/windows.txt";
	    } else if (SystemUtils.IS_OS_UNIX) {
	        resourcePath = "denylist/unix.txt";
	    } else {
	        throw new IllegalArgumentException(
	                "No denylist defined for operating system: `" + SystemUtils.OS_NAME + "`.");
	    }

	    logger.debug("Loading denylist for OS `{}` from resource: {}", SystemUtils.OS_NAME, resourcePath);

	    URL systemResource = getClass().getClassLoader().getResource(resourcePath);
	    if (systemResource == null) {
	        throw new IOException("Command denylist resource is missing: " + resourcePath);
	    }

	    try {
	        URLConnection conn = systemResource.openConnection();
	        conn.setUseCaches(false); 

	        String denylist;
	        try (InputStream in = conn.getInputStream()) {
	            denylist = IOUtils.toString(in, StandardCharsets.UTF_8);
	        }

	        String denylistValue = configurator.get(DENYLIST_PROP_NAME, null);
	        if (denylistValue != null) {
	            denylist = Strings.CS.replace(denylistValue, ActProcessor.SUPER_VALUE_PLACEHOLDER, denylist);
	        }
	        loadRules(denylist);

	    } catch (IOException e) {
	        throw new IOException("Unable to load command denylist from " + resourcePath + " (" + systemResource + ")", e);
	    }
	}

	/**
	 * Loads deny-list rules from the provided string.
	 *
	 * <p>
	 * This method is intended for internal initialization. Each rule is trimmed
	 * before parsing; blank lines and lines beginning with {@code #} are ignored.
	 * A {@code REGEX:} rule is compiled as a Java regular expression, while a
	 * {@code KEYWORD:} rule is retained for case-insensitive substring matching.
	 * Rules with any other prefix are ignored.
	 * </p>
	 *
	 * <p>
	 * A {@code null} or empty string produces no rules and is logged as a warning.
	 * Existing rules are retained when this method is called again. A
	 * {@code KEYWORD:} line with an empty value is retained as an empty keyword,
	 * which matches every command string.
	 * </p>
	 *
	 * @param rulesString string containing rule definitions, separated by line
	 *                    breaks; may be {@code null}
	 * @throws java.util.regex.PatternSyntaxException if a {@code REGEX:} rule is
	 *                                                 not a valid Java regular
	 *                                                 expression
	 */
	private void loadRules(String rulesString) {
		if (rulesString == null || rulesString.isEmpty()) {
			logger.warn("Rules string is empty or null.");
			return;
		}
		String[] lines = rulesString.split("\\r?\\n");
		for (String line : lines) {
			line = line.trim();
			if (line.isEmpty() || line.startsWith("#")) {
				continue;
			}
			if (line.startsWith("REGEX:")) {
				String regex = line.substring(6).trim();
				denyPatterns.add(Pattern.compile(regex));
			} else if (line.startsWith("KEYWORD:")) {
				String keyword = line.substring(8).trim();
				denyKeywords.add(keyword);
			}
		}
	}

	/**
	 * Checks whether the supplied command matches any deny-list rule.
	 *
	 * <p>
	 * Regular-expression rules are evaluated first and match anywhere in the
	 * command. If none matches, keyword rules are evaluated as
	 * case-insensitive substring searches. If the command matches a rule, a
	 * {@link DenyException} is thrown containing a message identifying the
	 * matched rule; otherwise this method returns normally.
	 * </p>
	 *
	 * @param command shell command to check; must not be {@code null}
	 * @throws DenyException if the command matches a deny-list rule
	 * @throws NullPointerException if {@code command} is {@code null}
	 */
	public void denyCheck(String command) throws DenyException {
		Objects.requireNonNull(command, "command must not be null");
		for (Pattern pattern : denyPatterns) {
			if (pattern.matcher(command).find()) {
				throw new DenyException("Pattern: " + pattern.pattern());
			}
		}

		String lowerCmd = command.toLowerCase();
		for (String keyword : denyKeywords) {
			if (lowerCmd.contains(keyword.toLowerCase())) {
				throw new DenyException("Keyword: " + keyword);
			}
		}
	}

}
