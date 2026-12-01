package io.github.lorenzobettini.p2utils.p2composite;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.core.runtime.URIUtil;
import org.eclipse.equinox.p2.core.ProvisionException;

/** Physical cleanup is planned only after every composite metadata update. */
final class DeployPhysicalCleanup {
	private final Path staging;
	private final Path realStaging;
	private final CompositeRepositoryService repositories;
	private final List<Removal> roots = new ArrayList<>();

	DeployPhysicalCleanup(Path staging, CompositeRepositoryService repositories) throws IOException {
		this.staging = staging;
		this.realStaging = staging.toRealPath();
		this.repositories = repositories;
	}

	void record(Path composite, String child, boolean failIfMissing) throws URISyntaxException {
		URI location = URIUtil.makeAbsolute(URIUtil.fromString(child), composite.toUri());
		roots.add(new Removal(location, failIfMissing));
	}

	void record(URI child, boolean failIfMissing) {
		roots.add(new Removal(child, failIfMissing));
	}

	List<Path> plan() throws IOException, ProvisionException {
		Set<Path> visited = new HashSet<>();
		Set<Path> toDelete = new LinkedHashSet<>();
		for (Removal root : roots) {
			visit(root.location(), root.failIfMissing(), visited, toDelete);
		}
		return toDelete.stream().sorted(Comparator.comparingInt(Path::getNameCount).reversed()).toList();
	}

	void delete(List<Path> paths) throws IOException {
		for (Path path : paths) {
			// Recheck immediately before deletion in case an earlier deletion changed a path.
			checkContained(path);
			if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
				Files.walkFileTree(path, new SimpleFileVisitor<>() {
					@Override
					public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
						Files.delete(file);
						return FileVisitResult.CONTINUE;
					}

					@Override
					public FileVisitResult postVisitDirectory(Path directory, IOException error) throws IOException {
						if (error != null) {
							throw error;
						}
						Files.delete(directory);
						return FileVisitResult.CONTINUE;
					}
				});
			}
		}
	}

	private void visit(URI location, boolean failIfMissing, Set<Path> visited, Set<Path> toDelete)
			throws IOException, ProvisionException {
		if (!"file".equalsIgnoreCase(location.getScheme()) || location.getAuthority() != null) {
			return;
		}
		Path path;
		try {
			path = Path.of(location).toAbsolutePath().normalize();
		} catch (IllegalArgumentException e) {
			throw new IOException("Invalid local child location: " + location, e);
		}
		checkContained(path);
		if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
			if (failIfMissing) {
				throw new IOException("Child directory does not exist: " + path);
			}
			return;
		}
		if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
			throw new IOException("Child is not a directory: " + path);
		}
		if (!visited.add(path)) {
			return;
		}
		if (isComposite(path)) {
			for (URI child : repositories.registeredChildren(path.toFile())) {
				visit(child, false, visited, toDelete);
			}
		}
		toDelete.add(path);
	}

	private void checkContained(Path path) throws IOException {
		if (path.equals(staging) || !path.startsWith(staging)) {
			throw new IOException("Refusing to delete child outside staging directory or staging root: " + path);
		}
		for (Path current = path; !current.equals(staging); current = current.getParent()) {
			if (Files.isSymbolicLink(current)) {
				throw new IOException("Refusing to delete child through a symbolic link: " + path);
			}
		}
		Path real = resolveExistingPath(path);
		if (real.equals(realStaging) || !real.startsWith(realStaging)) {
			throw new IOException("Refusing to delete child through a symbolic link or outside staging directory: " + path);
		}
	}

	private static boolean isComposite(Path path) {
		return Files.isRegularFile(path.resolve("compositeArtifacts.xml"), LinkOption.NOFOLLOW_LINKS)
				|| Files.isRegularFile(path.resolve("compositeArtifacts.jar"), LinkOption.NOFOLLOW_LINKS);
	}

	private static Path resolveExistingPath(Path path) throws IOException {
		Deque<Path> missing = new ArrayDeque<>();
		Path existing = path;
		while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
			missing.push(existing.getFileName());
			existing = existing.getParent();
			if (existing == null) {
				throw new IOException("Unable to resolve " + path);
			}
		}
		Path resolved = existing.toRealPath();
		while (!missing.isEmpty()) {
			resolved = resolved.resolve(missing.pop());
		}
		return resolved.normalize();
	}

	private record Removal(URI location, boolean failIfMissing) {
	}
}
