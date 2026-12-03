package il.morin.aromaplaylist;

import java.util.ArrayList;
import java.util.List;

/** Local, independently replaceable cleanup API. No storage, UI or network dependencies. */
final class PlaylistDeduplicator {
    interface Identity<T> {
        String title(T item);
        String artist(T item);
        String key(T item);
    }
    static final class Result<T> {
        final List<T> kept;
        final List<T> removed;
        Result(List<T> kept, List<T> removed) { this.kept = kept; this.removed = removed; }
    }
    private PlaylistDeduplicator() {}
    static <T> Result<T> clean(List<T> source, Identity<T> identity) {
        List<T> kept = new ArrayList<>(), removed = new ArrayList<>();
        for (T candidate : source) {
            boolean duplicate = false;
            if (candidate != null && !identity.title(candidate).trim().isEmpty()) {
                for (T previous : kept) {
                    if (previous != null && SongIdentity.isSameRecording(
                            identity.title(candidate), identity.artist(candidate), identity.key(candidate),
                            identity.title(previous), identity.artist(previous), identity.key(previous))) {
                        duplicate = true;
                        break;
                    }
                }
            }
            (duplicate ? removed : kept).add(candidate);
        }
        return new Result<>(kept, removed);
    }
}
