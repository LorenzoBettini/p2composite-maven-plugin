package io.github.lorenzobettini.p2utils.p2composite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.EnumSet;
import java.util.Set;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class P2RepositoryFileUtilsTest {

	@Rule
	public TemporaryFolder temporaryFolder = new TemporaryFolder();

	@Test
	public void mergePreservesDestinationOnlyFiles() throws Exception {
		Path root = temporaryFolder.newFolder().toPath();
		Path source = createRepository(root.resolve("source"), "new.txt", "new");
		Path output = root.resolve("output");
		Path staleFile = output.resolve("latest/stale.txt");
		Files.createDirectories(staleFile.getParent());
		Files.writeString(staleFile, "keep", StandardCharsets.UTF_8);

		P2RepositoryFileUtils.copyDirectoryContentsAs(source.toFile(), output.toFile(), "latest");

		assertThat(staleFile).hasContent("keep");
		assertThat(output.resolve("latest/new.txt")).hasContent("new");
	}

	@Test
	public void replaceRemovesDestinationOnlyFiles() throws Exception {
		Path root = temporaryFolder.newFolder().toPath();
		Path source = createRepository(root.resolve("source"), "new.txt", "new");
		Path output = root.resolve("output");
		Path staleFile = output.resolve("latest/stale.txt");
		Files.createDirectories(staleFile.getParent());
		Files.writeString(staleFile, "remove", StandardCharsets.UTF_8);

		P2RepositoryFileUtils.copyDirectoryContentsAs(source.toFile(), output.toFile(), "latest", true);

		assertThat(staleFile).doesNotExist();
		assertThat(output.resolve("latest/new.txt")).hasContent("new");
	}

	@Test
	public void missingSourceDoesNotDeleteExistingDestination() throws Exception {
		Path root = temporaryFolder.newFolder().toPath();
		Path output = root.resolve("output");
		Path staleFile = output.resolve("latest/stale.txt");
		Files.createDirectories(staleFile.getParent());
		Files.writeString(staleFile, "keep", StandardCharsets.UTF_8);

		assertThatThrownBy(() -> P2RepositoryFileUtils.copyDirectoryContentsAs(
				root.resolve("missing").toFile(), output.toFile(), "latest", true))
			.isInstanceOf(IOException.class);

		assertThat(staleFile).hasContent("keep");
	}

	@Test
	public void replacementRejectsOverlappingSourceAndDestination() throws Exception {
		Path root = temporaryFolder.newFolder().toPath();

		Path same = createRepository(root.resolve("same"), "keep.txt", "same");
		assertThatThrownBy(() -> P2RepositoryFileUtils.copyDirectoryContentsAs(same.toFile(), root.toFile(), "same", true))
			.isInstanceOf(IOException.class);
		assertThat(same.resolve("keep.txt")).hasContent("same");

		Path outer = root.resolve("outer");
		Path nestedSource = createRepository(outer.resolve("nested"), "keep.txt", "nested");
		assertThatThrownBy(() -> P2RepositoryFileUtils.copyDirectoryContentsAs(nestedSource.toFile(), root.toFile(), "outer", true))
			.isInstanceOf(IOException.class);
		assertThat(nestedSource.resolve("keep.txt")).hasContent("nested");

		Path source = createRepository(root.resolve("source"), "keep.txt", "source");
		assertThatThrownBy(() -> P2RepositoryFileUtils.copyDirectoryContentsAs(source.toFile(), root.toFile(), "source/latest", true))
			.isInstanceOf(IOException.class);
		assertThat(source.resolve("keep.txt")).hasContent("source");
	}

	@Test
	public void replacementRejectsEscapingDestinationPaths() throws Exception {
		Path root = temporaryFolder.newFolder().toPath();
		Path source = createRepository(root.resolve("source"), "new.txt", "new");
		Path output = root.resolve("output");
		Path outside = root.resolve("outside");
		Path outsideFile = outside.resolve("stale.txt");
		Files.createDirectories(outside);
		Files.writeString(outsideFile, "keep", StandardCharsets.UTF_8);

		assertThatThrownBy(() -> P2RepositoryFileUtils.copyDirectoryContentsAs(source.toFile(), output.toFile(), "../outside", true))
			.isInstanceOf(IOException.class);

		assertThat(outsideFile).hasContent("keep");
	}

	@Test
	public void replacementRejectsDestinationSymlinkEscapingOutput() throws Exception {
		Path root = temporaryFolder.newFolder().toPath();
		Path source = createRepository(root.resolve("source"), "new.txt", "new");
		Path output = Files.createDirectories(root.resolve("output"));
		Path outside = Files.createDirectories(root.resolve("outside"));
		Path outsideFile = outside.resolve("stale.txt");
		Files.writeString(outsideFile, "keep", StandardCharsets.UTF_8);
		try {
			Files.createSymbolicLink(output.resolve("latest"), outside);
		} catch (IOException | UnsupportedOperationException | SecurityException e) {
			Assume.assumeNoException(e);
		}

		assertThatThrownBy(() -> P2RepositoryFileUtils.copyDirectoryContentsAs(source.toFile(), output.toFile(), "latest", true))
			.isInstanceOf(IOException.class);

		assertThat(outsideFile).hasContent("keep");
	}

	@Test
	public void replacementDoesNotFollowSymlinksInsideDestination() throws Exception {
		Path root = temporaryFolder.newFolder().toPath();
		Path source = createRepository(root.resolve("source"), "keep.txt", "keep");
		Path output = Files.createDirectories(root.resolve("output"));
		Path destination = Files.createDirectories(output.resolve("latest"));
		try {
			Files.createSymbolicLink(destination.resolve("source-link"), source);
		} catch (IOException | UnsupportedOperationException | SecurityException e) {
			Assume.assumeNoException(e);
		}

		P2RepositoryFileUtils.copyDirectoryContentsAs(source.toFile(), output.toFile(), "latest", true);

		assertThat(source.resolve("keep.txt")).hasContent("keep");
		assertThat(destination.resolve("source-link")).doesNotExist();
		assertThat(destination.resolve("keep.txt")).hasContent("keep");
	}

	@Test
	public void replacementPropagatesDestinationDeletionFailureWhenPermissionsAreEnforced() throws Exception {
		Path root = temporaryFolder.newFolder().toPath();
		Path source = createRepository(root.resolve("source"), "new.txt", "new");
		Path output = root.resolve("output");
		Path destination = output.resolve("latest");
		Path staleFile = destination.resolve("stale.txt");
		Files.createDirectories(destination);
		Files.writeString(staleFile, "keep", StandardCharsets.UTF_8);

		Set<PosixFilePermission> originalPermissions;
		try {
			originalPermissions = Files.getPosixFilePermissions(destination);
		} catch (UnsupportedOperationException e) {
			Assume.assumeNoException(e);
			return;
		}

		try {
			Files.setPosixFilePermissions(destination,
					EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_EXECUTE));
			Assume.assumeFalse("Current user can still write to the restricted directory", Files.isWritable(destination));

			try {
				P2RepositoryFileUtils.copyDirectoryContentsAs(source.toFile(), output.toFile(), "latest", true);
				Assume.assumeTrue("Filesystem permits deleting from the restricted directory", false);
			} catch (IOException e) {
				assertThat(staleFile).hasContent("keep");
			}
		} finally {
			Files.setPosixFilePermissions(destination, originalPermissions);
		}
	}

	private Path createRepository(Path directory, String fileName, String content) throws IOException {
		Files.createDirectories(directory);
		Path file = directory.resolve(fileName);
		Files.writeString(file, content, StandardCharsets.UTF_8);
		return directory;
	}
}
