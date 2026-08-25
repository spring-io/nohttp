/*
 * Copyright 2002-2020 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.spring.nohttp.file;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A {@link Predicate} that matches {@link File}s that are ignored according to the
 * rules of a {@code .gitignore} file, so that the same set of exclusions git already
 * applies can be reused to keep those files out of nohttp scanning.
 *
 * <p>Supports the most commonly used {@code .gitignore} syntax: comments, blank lines,
 * negation ({@code !}), directory-only patterns (trailing {@code /}), anchored patterns
 * (patterns containing a {@code /} other than a trailing one, or a leading {@code /}),
 * and the glob wildcards {@code *}, {@code **}, {@code ?}, and {@code [...]}. As with
 * git itself, later lines take precedence over earlier ones, so a negated pattern can
 * re-include a file that an earlier pattern excluded.
 *
 * <p>This implementation only considers a single {@code .gitignore} file (typically the
 * one at the root of a repository or project); nested {@code .gitignore} files in
 * subdirectories are not supported.
 */
public final class GitIgnoreFileFilter implements Predicate<File> {

	private final Path baseDir;

	private final List<Rule> rules;

	private GitIgnoreFileFilter(Path baseDir, List<Rule> rules) {
		this.baseDir = baseDir;
		this.rules = rules;
	}

	/**
	 * Creates a {@link GitIgnoreFileFilter} for the {@code .gitignore} file directly
	 * within the supplied base directory, if one exists.
	 * @param baseDir the directory that paths tested by the returned filter are
	 * relative to, and in which to look for a {@code .gitignore} file
	 * @return a {@link GitIgnoreFileFilter}, or {@link Optional#empty()} if {@code
	 * baseDir} does not contain a {@code .gitignore} file
	 */
	public static Optional<GitIgnoreFileFilter> forBaseDir(File baseDir) {
		if (baseDir == null) {
			throw new IllegalArgumentException("baseDir cannot be null");
		}
		File gitignore = new File(baseDir, ".gitignore");
		if (!gitignore.isFile()) {
			return Optional.empty();
		}
		return Optional.of(forFile(baseDir, gitignore));
	}

	/**
	 * Creates a {@link GitIgnoreFileFilter} from the supplied {@code .gitignore} file.
	 * @param baseDir the directory that paths tested by the returned filter are
	 * relative to
	 * @param gitignoreFile the {@code .gitignore} file to read the patterns from
	 * @return a {@link GitIgnoreFileFilter}
	 */
	public static GitIgnoreFileFilter forFile(File baseDir, File gitignoreFile) {
		if (baseDir == null) {
			throw new IllegalArgumentException("baseDir cannot be null");
		}
		if (gitignoreFile == null) {
			throw new IllegalArgumentException("gitignoreFile cannot be null");
		}
		List<String> lines;
		try {
			lines = Files.readAllLines(gitignoreFile.toPath());
		} catch (IOException ex) {
			throw new UncheckedIOException("Failed to read " + gitignoreFile, ex);
		}
		List<Rule> rules = new ArrayList<>();
		for (String line : lines) {
			Rule rule = Rule.parse(line);
			if (rule != null) {
				rules.add(rule);
			}
		}
		return new GitIgnoreFileFilter(baseDir.toPath().toAbsolutePath().normalize(), rules);
	}

	/**
	 * Determines if the supplied {@link File} is ignored according to the {@code
	 * .gitignore} patterns provided to this filter.
	 * @param file the file to check; may refer to a regular file or a directory
	 * @return true if the file is ignored
	 */
	@Override
	public boolean test(File file) {
		String relativePath = relativize(file);
		if (relativePath == null) {
			return false;
		}
		boolean ignored = false;
		for (Rule rule : this.rules) {
			if (rule.matches(relativePath, file)) {
				ignored = !rule.negated;
			}
		}
		return ignored;
	}

	private String relativize(File file) {
		Path target = file.toPath().toAbsolutePath().normalize();
		if (!target.startsWith(this.baseDir) || target.equals(this.baseDir)) {
			return null;
		}
		return this.baseDir.relativize(target).toString().replace(File.separatorChar, '/');
	}

	/**
	 * A single parsed line from a {@code .gitignore} file.
	 */
	private static final class Rule {

		private final boolean negated;

		private final boolean directoryOnly;

		private final Pattern pattern;

		private Rule(boolean negated, boolean directoryOnly, Pattern pattern) {
			this.negated = negated;
			this.directoryOnly = directoryOnly;
			this.pattern = pattern;
		}

		boolean matches(String relativePath, File file) {
			Matcher matcher = this.pattern.matcher(relativePath);
			if (!matcher.matches()) {
				return false;
			}
			if (this.directoryOnly) {
				String rest = matcher.group("rest");
				boolean exactLeafMatch = (rest == null || rest.isEmpty());
				if (exactLeafMatch && !file.isDirectory()) {
					// The pattern only matches directories, and this exact path is a
					// plain file rather than a directory, so this rule does not apply.
					return false;
				}
			}
			return true;
		}

		static Rule parse(String line) {
			String pattern = line.trim();
			boolean negated = false;
			if (pattern.startsWith("\\#") || pattern.startsWith("\\!")) {
				pattern = pattern.substring(1);
			}
			else if (pattern.isEmpty() || pattern.startsWith("#")) {
				return null;
			}
			else if (pattern.startsWith("!")) {
				negated = true;
				pattern = pattern.substring(1);
			}
			boolean directoryOnly = pattern.endsWith("/");
			if (directoryOnly) {
				pattern = pattern.substring(0, pattern.length() - 1);
			}
			if (pattern.isEmpty()) {
				return null;
			}
			// A '/' anywhere but a (now removed) trailing position anchors the pattern
			// to the base directory; otherwise it matches at any depth.
			boolean anchored = pattern.contains("/");
			if (pattern.startsWith("/")) {
				pattern = pattern.substring(1);
			}
			String rooted = anchored ? pattern : ("**/" + pattern);
			String regex = "^" + toRegexBody(rooted) + "(?<rest>/.*)?$";
			return new Rule(negated, directoryOnly, Pattern.compile(regex));
		}

		/**
		 * Translates a {@code .gitignore} glob (already known to be rooted at the base
		 * directory, i.e. with no leading {@code /} and, if unanchored, prefixed with
		 * {@code **}{@code /}) into the body of a regular expression that matches a
		 * {@code /}-separated relative path.
		 */
		private static String toRegexBody(String pattern) {
			if (pattern.equals("**")) {
				return ".*";
			}
			if (pattern.endsWith("/**")) {
				// Matching everything inside the directory matched by the remaining
				// pattern is already handled by the "(?<rest>/.*)?" suffix appended
				// to every rule's regex, so the trailing "/**" can simply be dropped.
				pattern = pattern.substring(0, pattern.length() - 3);
			}
			StringBuilder regex = new StringBuilder();
			int length = pattern.length();
			int i = 0;
			while (i < length) {
				if (pattern.startsWith("**/", i)) {
					regex.append("(?:[^/]+/)*");
					i += 3;
					continue;
				}
				char c = pattern.charAt(i);
				if (c == '*') {
					regex.append("[^/]*");
					i++;
				}
				else if (c == '?') {
					regex.append("[^/]");
					i++;
				}
				else if (c == '[') {
					int end = pattern.indexOf(']', i + 1);
					if (end < 0) {
						regex.append("\\[");
						i++;
					}
					else {
						String charClass = pattern.substring(i + 1, end);
						if (charClass.startsWith("!")) {
							charClass = "^" + charClass.substring(1);
						}
						regex.append('[').append(charClass).append(']');
						i = end + 1;
					}
				}
				else if (c == '\\' && i + 1 < length) {
					regex.append(escapeLiteral(pattern.charAt(i + 1)));
					i += 2;
				}
				else if (c == '/') {
					regex.append('/');
					i++;
				}
				else {
					regex.append(escapeLiteral(c));
					i++;
				}
			}
			return regex.toString();
		}

		private static String escapeLiteral(char c) {
			if (".^$+{}()|[]\\*?/".indexOf(c) >= 0) {
				return "\\" + c;
			}
			return String.valueOf(c);
		}
	}
}
