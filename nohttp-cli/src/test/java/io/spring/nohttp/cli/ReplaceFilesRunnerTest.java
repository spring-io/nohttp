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

package io.spring.nohttp.cli;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import picocli.CommandLine;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.assertj.core.api.Assertions.assertThat;

public class ReplaceFilesRunnerTest {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	@Test
	public void callWhenGitIgnoredThenExcludedByDefault() throws Exception {
		File dir = this.temp.newFolder();
		writeFile(dir, ".gitignore", "ignored.txt\n");
		writeFile(dir, "ignored.txt", "http://ignored.nohttp-cli-test.acme");
		writeFile(dir, "found.txt", "http://found.nohttp-cli-test.acme");

		ReplaceFilesRunner runner = createRunner("-T", dir.getPath());

		assertThat(runner.call()).isEqualTo(1);
	}

	@Test
	public void callWhenGitIgnoreDisabledThenIncluded() throws Exception {
		File dir = this.temp.newFolder();
		writeFile(dir, ".gitignore", "ignored.txt\n");
		writeFile(dir, "ignored.txt", "http://ignored.nohttp-cli-test.acme");
		writeFile(dir, "found.txt", "http://found.nohttp-cli-test.acme");

		ReplaceFilesRunner runner = createRunner("-T", "-g", dir.getPath());

		assertThat(runner.call()).isEqualTo(2);
	}

	@Test
	public void callWhenNoGitignoreThenDoesNotFail() throws Exception {
		File dir = this.temp.newFolder();
		writeFile(dir, "found.txt", "http://example.com");

		ReplaceFilesRunner runner = createRunner("-T", dir.getPath());

		assertThat(runner.call()).isEqualTo(1);
	}

	private static ReplaceFilesRunner createRunner(String... args) {
		ReplaceFilesRunner runner = new ReplaceFilesRunner();
		CommandLine.populateCommand(runner, args);
		return runner;
	}

	private static void writeFile(File dir, String name, String content) throws IOException {
		Files.write(new File(dir, name).toPath(), content.getBytes());
	}
}
