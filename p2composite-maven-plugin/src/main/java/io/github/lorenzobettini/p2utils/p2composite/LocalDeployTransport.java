package io.github.lorenzobettini.p2utils.p2composite;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributeView;
import java.util.HashMap;
import java.util.Map;

import org.apache.maven.plugin.logging.Log;

/** Directory transport for offline deployment tests. Both roots must already exist or be safe to create. */
final class LocalDeployTransport implements DeployTransport {
	private final Path remote;
	private final Path staging;
	private final Log log;

	LocalDeployTransport(Path remote, Path staging, Log log) throws IOException {
		this.remote = remote;
		this.staging = staging;
		this.log = log;
		if (!Files.isDirectory(remote) || Files.isSymbolicLink(remote)) {
			throw new IOException("Local remote must be an existing, non-symbolic-link directory: " + remote);
		}
		Path realRemote = remote.toRealPath();
		Path realStaging = resolveExistingPath(staging);
		if (realRemote.startsWith(realStaging) || realStaging.startsWith(realRemote)) {
			throw new IOException("Local remote and staging directory must not overlap");
		}
	}

	@Override
	public void fetch() throws IOException {
		clearStaging(staging);
		copyTree(remote, staging);
	}

	@Override
	public void publish() throws IOException {
		if (isUnchanged()) {
			log.info("Local site is unchanged; publication skipped");
			return;
		}
		log.info("Publishing staged site to local directory " + remote);
		// A remote symlink added after fetch must not turn a local publish into an outside write.
		if (Files.isSymbolicLink(remote) || !Files.isDirectory(remote)) {
			throw new IOException("Local remote changed during deployment: " + remote);
		}
		deleteContents(remote);
		copyTree(staging, remote);
	}

	private boolean isUnchanged() throws IOException {
		Map<Path, Path> remoteFiles = filesByRelativePath(remote);
		Map<Path, Path> stagedFiles = filesByRelativePath(staging);
		if (!remoteFiles.keySet().equals(stagedFiles.keySet())) {
			return false;
		}
		for (Path relative : remoteFiles.keySet()) {
			Path remoteFile = remoteFiles.get(relative);
			Path stagedFile = stagedFiles.get(relative);
			if ((remoteFile == null) != (stagedFile == null)
					|| (remoteFile != null && Files.mismatch(remoteFile, stagedFile) != -1)) {
				return false;
			}
		}
		return true;
	}

	static void clearStaging(Path staging) throws IOException {
		if (Files.isSymbolicLink(staging)) {
			throw new IOException("Staging directory must not be a symbolic link: " + staging);
		}
		if (Files.exists(staging, LinkOption.NOFOLLOW_LINKS)) {
			if (!Files.isDirectory(staging, LinkOption.NOFOLLOW_LINKS)) {
				throw new IOException("Staging path is not a directory: " + staging);
			}
			deleteContents(staging);
		} else {
			Files.createDirectories(staging);
		}
	}

	private static void deleteContents(Path root) throws IOException {
		try (var children = Files.list(root)) {
			for (Path child : children.toList()) {
				Files.walkFileTree(child, new SimpleFileVisitor<>() {
					@Override
					public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
						try {
							Files.delete(file);
						} catch (AccessDeniedException e) {
							// Git marks loose objects read-only on Windows. Clear that attribute only
							// when it caused the deletion failure, then retry the same file.
							DosFileAttributeView dos = Files.getFileAttributeView(file, DosFileAttributeView.class,
									LinkOption.NOFOLLOW_LINKS);
							if (!attributes.isRegularFile() || dos == null || !dos.readAttributes().isReadOnly()) {
								throw e;
							}
							dos.setReadOnly(false);
							Files.delete(file);
						}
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

	private static void copyTree(Path source, Path destination) throws IOException {
		Files.walkFileTree(source, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
				if (attributes.isSymbolicLink()) {
					throw new IOException("Symbolic links are unsupported in local site: " + directory);
				}
				Files.createDirectories(destination.resolve(source.relativize(directory)));
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
				if (!attributes.isRegularFile()) {
					throw new IOException("Non-regular file is unsupported in local site: " + file);
				}
				Files.copy(file, destination.resolve(source.relativize(file)));
				return FileVisitResult.CONTINUE;
			}
		});
	}

	private static Map<Path, Path> filesByRelativePath(Path root) throws IOException {
		Map<Path, Path> files = new HashMap<>();
		Files.walkFileTree(root, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
				if (attributes.isSymbolicLink()) {
					throw new IOException("Symbolic links are unsupported in local site: " + directory);
				}
				files.put(root.relativize(directory), null);
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
				if (!attributes.isRegularFile()) {
					throw new IOException("Non-regular file is unsupported in local site: " + file);
				}
				files.put(root.relativize(file), file);
				return FileVisitResult.CONTINUE;
			}
		});
		return files;
	}

	private static Path resolveExistingPath(Path path) throws IOException {
		Path existing = path;
		while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
			existing = existing.getParent();
		}
		return existing.toRealPath().resolve(existing.relativize(path)).normalize();
	}
}
