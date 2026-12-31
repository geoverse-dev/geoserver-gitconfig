package dev.geoverse.geoserver.gitconfig;

import dev.geoverse.jgitconfig.GitConfig;
import java.nio.file.Path;

/** Optional host scheduling boundary. Requests contain immutable IDs and no credentials. */
public interface ActivationDispatcher {
    enum Kind { RESTORE, FAST_FORWARD, CHECKOUT, BRANCH }
    record Request(Kind kind,String target,String branch,String previousCommit,String previousBranch,String message,GitConfig.Identity actor) {}
    void submit(Path root,Request request) throws Exception;
    boolean active();
    boolean workerThread();
    String summary();
}
