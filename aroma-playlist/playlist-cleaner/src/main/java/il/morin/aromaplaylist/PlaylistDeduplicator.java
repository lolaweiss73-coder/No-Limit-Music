package il.morin.aromaplaylist;

import java.util.ArrayList;
import java.util.List;

/** Local, independently replaceable cleanup API. No storage, UI or network dependencies. */
public final class PlaylistDeduplicator {
    public interface Identity<T> {
        String title(T item);
        String artist(T item);
        String key(T item);
    }
    public static final class Result<T> {
        public final List<T> kept;
        public final List<T> removed;
        Result(List<T> kept, List<T> removed) { this.kept = kept; this.removed = removed; }
    }
    private PlaylistDeduplicator() {}
    /** Return a new list; never mutate the input. */
    public static <T> List<T> cleanList(List<T> source, Identity<T> identity) {
        return clean(source, identity).kept;
    }
    public static <T> Result<T> clean(List<T> source, Identity<T> identity) {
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
