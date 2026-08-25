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

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

public class GitIgnoreFileFilterTest {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	@Test
	public void forBaseDirWhenBaseDirNullThenIllegalArgumentException() {
		assertThatCode(() -> GitIgnoreFileFilter.forBaseDir(null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("baseDir cannot be null");
	}

	@Test
	public void forFileWhenGitignoreFileNullThenIllegalArgumentException() throws IOException {
		File baseDir = this.temp.newFolder();
		assertThatCode(() -> GitIgnoreFileFilter.forFile(baseDir, null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("gitignoreFile cannot be null");
	}

	@Test
	public void forBaseDirWhenNoGitignoreThenEmpty() throws IOException {
		File baseDir = this.temp.newFolder();

		assertThat(GitIgnoreFileFilter.forBaseDir(baseDir)).isEmpty();
	}

	@Test
	public void forBaseDirWhenGitignoreThenPresent() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "*.log");

		assertThat(GitIgnoreFileFilter.forBaseDir(baseDir)).isPresent();
	}

	@Test
	public void testWhenFileNotUnderBaseDirThenNotIgnored() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "*.log");
		File outside = this.temp.newFile("outside.log");

		assertThat(filterFor(baseDir).test(outside)).isFalse();
	}

	@Test
	public void testWhenBlankOrCommentLinesThenIgnored() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "", "   ", "# a comment", "kept.txt is not really excluded");
		File kept = newFile(baseDir, "kept.txt");

		assertThat(filterFor(baseDir).test(kept)).isFalse();
	}

	@Test
	public void testWhenUnanchoredPatternThenMatchesAtAnyDepth() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "*.log");
		File rootLog = newFile(baseDir, "root.log");
		File nestedLog = newFile(baseDir, "a/b/nested.log");
		File kept = newFile(baseDir, "kept.txt");

		GitIgnoreFileFilter filter = filterFor(baseDir);
		assertThat(filter.test(rootLog)).isTrue();
		assertThat(filter.test(nestedLog)).isTrue();
		assertThat(filter.test(kept)).isFalse();
	}

	@Test
	public void testWhenAnchoredPatternThenOnlyMatchesAtBaseDir() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "/only-root.txt");
		File atRoot = newFile(baseDir, "only-root.txt");
		File nested = newFile(baseDir, "a/only-root.txt");

		GitIgnoreFileFilter filter = filterFor(baseDir);
		assertThat(filter.test(atRoot)).isTrue();
		assertThat(filter.test(nested)).isFalse();
	}

	@Test
	public void testWhenDirectoryOnlyPatternThenExcludesContentsAtAnyDepth() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "build/");
		File topLevel = newFile(baseDir, "build/output.txt");
		File nested = newFile(baseDir, "a/build/output.txt");

		GitIgnoreFileFilter filter = filterFor(baseDir);
		assertThat(filter.test(topLevel)).isTrue();
		assertThat(filter.test(nested)).isTrue();
	}

	@Test
	public void testWhenDirectoryOnlyPatternMatchesPlainFileThenNotIgnored() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "onlydir/");
		File plainFile = newFile(baseDir, "onlydir");

		assertThat(filterFor(baseDir).test(plainFile)).isFalse();
	}

	@Test
	public void testWhenDirectoryOnlyPatternMatchesActualDirectoryThenIgnored() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "onlydir/");
		File dir = new File(baseDir, "onlydir");
		dir.mkdirs();

		assertThat(filterFor(baseDir).test(dir)).isTrue();
	}

	@Test
	public void testWhenLeadingDoubleStarThenMatchesAtAnyDepth() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "**/deep.txt");
		File atRoot = newFile(baseDir, "deep.txt");
		File nested = newFile(baseDir, "a/b/deep.txt");

		GitIgnoreFileFilter filter = filterFor(baseDir);
		assertThat(filter.test(atRoot)).isTrue();
		assertThat(filter.test(nested)).isTrue();
	}

	@Test
	public void testWhenMiddleDoubleStarThenMatchesZeroOrMoreDirectories() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "a/**/b");
		File zeroDirs = newFile(baseDir, "a/b");
		File multipleDirs = newFile(baseDir, "a/x/y/b");
		File notMatched = newFile(baseDir, "c/b");

		GitIgnoreFileFilter filter = filterFor(baseDir);
		assertThat(filter.test(zeroDirs)).isTrue();
		assertThat(filter.test(multipleDirs)).isTrue();
		assertThat(filter.test(notMatched)).isFalse();
	}

	@Test
	public void testWhenCharacterClassThenMatches() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "weird[ab].txt");
		File matches = newFile(baseDir, "weirda.txt");
		File doesNotMatch = newFile(baseDir, "weirdc.txt");

		GitIgnoreFileFilter filter = filterFor(baseDir);
		assertThat(filter.test(matches)).isTrue();
		assertThat(filter.test(doesNotMatch)).isFalse();
	}

	@Test
	public void testWhenNegatedPatternThenReIncludes() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "neg/*", "!neg/keep.txt");
		File excluded = newFile(baseDir, "neg/a.txt");
		File reincluded = newFile(baseDir, "neg/keep.txt");

		GitIgnoreFileFilter filter = filterFor(baseDir);
		assertThat(filter.test(excluded)).isTrue();
		assertThat(filter.test(reincluded)).isFalse();
	}

	@Test
	public void testWhenNegatedPatternInsideExcludedDirectoryThenReIncludes() throws IOException {
		File baseDir = this.temp.newFolder();
		writeGitignore(baseDir, "excluded/", "!excluded/keep.txt");
		File excludedDir = new File(baseDir, "excluded");
		excludedDir.mkdirs();
		File other = newFile(baseDir, "excluded/other.txt");
		File kept = newFile(baseDir, "excluded/keep.txt");

		GitIgnoreFileFilter filter = filterFor(baseDir);
		assertThat(filter.test(excludedDir)).isTrue();
		assertThat(filter.test(other)).isTrue();
		assertThat(filter.test(kept)).isFalse();
	}

	private static GitIgnoreFileFilter filterFor(File baseDir) {
		Optional<GitIgnoreFileFilter> filter = GitIgnoreFileFilter.forBaseDir(baseDir);
		assertThat(filter).isPresent();
		return filter.get();
	}

	private static void writeGitignore(File baseDir, String... lines) throws IOException {
		File gitignore = new File(baseDir, ".gitignore");
		StringBuilder content = new StringBuilder();
		for (String line : lines) {
			content.append(line).append('\n');
		}
		java.nio.file.Files.write(gitignore.toPath(), content.toString().getBytes());
	}

	private static File newFile(File baseDir, String relativePath) throws IOException {
		File file = new File(baseDir, relativePath);
		file.getParentFile().mkdirs();
		file.createNewFile();
		return file;
	}
}
