/*
 * Copyright 2002-2019 the original author or authors.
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

package io.spring.nohttp.checkstyle.check;

import com.puppycrawl.tools.checkstyle.DefaultConfiguration;
import com.puppycrawl.tools.checkstyle.api.FileText;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.assertj.core.api.Assertions.*;

/**
 * @author Rob Winch
 */
public class NoHttpCheckTest {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private NoHttpCheck check = new NoHttpCheck();

	@Test
	public void setAllowlistFilenameWhenNullThenIllegalArgumentException() {
		assertThatCode(() -> this.check.setAllowlistFileName(null))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessage("allowlistFileName cannot be null");
	}

	@Test
	public void setAllowlistWhenNullThenIllegalArgumentException() {
		assertThatCode(() -> this.check.setAllowlist(null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("allowlist cannot be null");
	}

	@Test
	public void setBaseDirWhenNullThenIllegalArgumentException() {
		assertThatCode(() -> this.check.setBaseDir(null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("baseDir cannot be null");
	}

	@Test
	public void getExternalResourceLocationsWhenNoAllowlistlistThenEmpty() throws IOException {
		this.check.setBaseDir(this.temp.newFolder().getPath());
		assertThat(this.check.getExternalResourceLocations()).isEmpty();
	}

	@Test
	public void getExternalResourceLocationsWhenAllowlistlistThenEmpty() throws IOException {
		this.check.setBaseDir(this.temp.newFolder().getPath());
		String allowlistFileName = "allowlist.lines";
		this.check.setAllowlistFileName(allowlistFileName);
		assertThat(this.check.getExternalResourceLocations()).containsOnly(allowlistFileName);
	}

	@Test
	public void getExternalResourceLocationsWhenGitIgnoreThenIncludesGitIgnore() throws IOException {
		File baseDir = this.temp.newFolder();
		File gitignore = writeGitignore(baseDir);
		this.check.setBaseDir(baseDir.getPath());

		assertThat(this.check.getExternalResourceLocations()).containsOnly(gitignore.getPath());
	}

	@Test
	public void getExternalResourceLocationsWhenGitIgnoreAndUseGitIgnoreDisabledThenEmpty() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir);
		this.check.setBaseDir(baseDir.getPath());
		this.check.setUseGitIgnore(false);

		assertThat(this.check.getExternalResourceLocations()).isEmpty();
	}

	@Test
	public void processWhenGitIgnoredThenNoViolationsLogged() throws Exception {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "ignored.txt");
		File file = newFile(baseDir, "ignored.txt", "http://example.com");
		this.check.setBaseDir(baseDir.getPath());
		this.check.configure(new DefaultConfiguration("NoHttpCheck"));

		assertThat(this.check.process(file, fileTextFor(file))).isEmpty();
	}

	@Test
	public void processWhenNotGitIgnoredThenViolationsLogged() throws Exception {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "ignored.txt");
		File file = newFile(baseDir, "found.txt", "http://example.com");
		this.check.setBaseDir(baseDir.getPath());
		this.check.configure(new DefaultConfiguration("NoHttpCheck"));

		assertThat(this.check.process(file, fileTextFor(file))).isNotEmpty();
	}

	@Test
	public void processWhenGitIgnoredAndUseGitIgnoreDisabledThenViolationsLogged() throws Exception {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "ignored.txt");
		File file = newFile(baseDir, "ignored.txt", "http://example.com");
		this.check.setBaseDir(baseDir.getPath());
		this.check.setUseGitIgnore(false);
		this.check.configure(new DefaultConfiguration("NoHttpCheck"));

		assertThat(this.check.process(file, fileTextFor(file))).isNotEmpty();
	}

	private static FileText fileTextFor(File file) throws IOException {
		return new FileText(file, StandardCharsets.UTF_8.name());
	}

	private static File writeGitignore(File baseDir, String... patterns) throws IOException {
		File gitignore = new File(baseDir, ".gitignore");
		StringBuilder content = new StringBuilder();
		for (String pattern : patterns) {
			content.append(pattern).append('\n');
		}
		if (patterns.length == 0) {
			content.append("*.log\n");
		}
		Files.write(gitignore.toPath(), content.toString().getBytes());
		return gitignore;
	}

	private static File newFile(File baseDir, String relativePath, String content) throws IOException {
		File file = new File(baseDir, relativePath);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), content.getBytes());
		return file;
	}
}