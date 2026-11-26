import com.github.chriskn.gitlens.config.GitlensConfig;
import com.github.chriskn.gitlens.model.ChangeType;
import com.github.chriskn.gitlens.model.Commit;
import com.github.chriskn.gitlens.model.FileChange;
import com.github.chriskn.gitlens.model.RepositorySnapshot;
import com.github.chriskn.gitlens.reader.GitHistoryReader;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.diff.Edit;
import org.eclipse.jgit.diff.RawText;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.ObjectLoader;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.revwalk.filter.RevFilter;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.util.io.DisabledOutputStream;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Phase-8 benchmark harness (not part of the product).
 *  Modes: jgit, jgit-blame (PoC reader), jgit-par, gitlog, gitlog-par, gitlog-drain, loc.
 *  -Dthreads=N, -Dgitlog.args="-M60% --histogram". */
public class Bench {

    record Chg(String path, int added, int deleted, boolean binary, boolean rename) {}
    record Cmt(String sha, String author, String email, String committer, long ts, String zone, String msg, List<Chg> changes) {}

    static final String FMT = "%x01%H%x00%an%x00%ae%x00%cn%x00%ct%x00%ci%x00%B%x02";

    public static void main(String[] a) throws Exception {
        String mode = a[0];
        Path repo = Path.of(a[1]);
        int threads = Integer.getInteger("threads", 8);
        String[] diffArgs = System.getProperty("gitlog.args", "-M60% --histogram").trim().split("\\s+");
        long t0 = System.nanoTime();
        long extra = 0;
        List<Cmt> all = null;
        long commits = 0, changes = 0, added = 0, deleted = 0, renames = 0, binaries = 0;
        switch (mode) {
            case "jgit", "jgit-blame" -> {
                boolean blame = mode.equals("jgit-blame");
                GitlensConfig d = new GitlensConfig();
                GitlensConfig c = new GitlensConfig(d.getExcludePaths(), d.getIncludePaths(), d.getIssueKeyPatterns(),
                        d.getFeatureTags(), d.getConventionalCommits(), d.getThresholds(), d.getAnonymize(), d.getCodeHealth(),
                        null, null, d.getExtraExcludePaths(), d.getExtraIncludePaths(), true, !blame, null);
                RepositorySnapshot s = new GitHistoryReader().read(repo, c);
                for (Commit cm : s.getCommits()) {
                    commits++;
                    for (FileChange f : cm.getChanges()) {
                        changes++;
                        added += f.getLinesAdded();
                        deleted += f.getLinesDeleted();
                        if (f.getChangeType() == ChangeType.RENAMED) renames++;
                        if (f.isBinary()) binaries++;
                    }
                }
                extra = s.getBlameEntries().size();
            }
            case "jgit-par" -> all = jgitParallel(repo, threads);
            case "gitlog" -> {
                Process p = start(repo, diffArgs, null);
                all = parse(new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8), 1 << 16));
                check(p);
            }
            case "gitlog-drain" -> {
                Process p = start(repo, diffArgs, null);
                extra = p.getInputStream().transferTo(OutputStream.nullOutputStream());
                check(p);
            }
            case "gitlog-par" -> all = gitlogParallel(repo, diffArgs, threads, 0);
            case "gitlog-wq" -> all = gitlogParallel(repo, diffArgs, threads, Integer.getInteger("chunk", 200));
            case "loc" -> {
                try (Repository r = new FileRepositoryBuilder().setGitDir(new File(repo.toFile(), ".git")).build();
                     RevWalk w = new RevWalk(r); TreeWalk tw = new TreeWalk(r)) {
                    tw.addTree(w.parseCommit(r.resolve(Constants.HEAD)).getTree());
                    tw.setRecursive(true);
                    long gitlinks = 0;
                    while (tw.next()) {
                        if (tw.getFileMode(0) == org.eclipse.jgit.lib.FileMode.GITLINK) { gitlinks++; extra = gitlinks; continue; }
                        ObjectLoader l = r.open(tw.getObjectId(0));
                        byte[] bytes = l.getBytes();
                        changes++;
                        if (RawText.isBinary(bytes)) { binaries++; continue; }
                        long n = 0;
                        for (byte b : bytes) if (b == '\n') n++;
                        added += n;
                    }
                }
            }
            default -> throw new IllegalArgumentException(mode);
        }
        if (all != null) {
            for (Cmt cm : all) {
                commits++;
                for (Chg f : cm.changes()) {
                    changes++; added += f.added(); deleted += f.deleted();
                    if (f.rename()) renames++;
                    if (f.binary()) binaries++;
                }
            }
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.printf("RESULT mode=%s ms=%d commits=%d changes=%d added=%d deleted=%d renames=%d binaries=%d extra=%d%n",
                mode, ms, commits, changes, added, deleted, renames, binaries, extra);
    }

    // ---------------------------------------------------------------- git subprocess

    static Process start(Path repo, String[] diffArgs, String[] stdinMode) throws Exception {
        List<String> cmd = new ArrayList<>(List.of("git", "-C", repo.toString(), "-c", "core.quotepath=false", "log"));
        if (stdinMode == null) cmd.addAll(List.of("--no-merges", "--numstat", "--format=" + FMT));
        else cmd.addAll(List.of("--stdin", "--no-walk=unsorted", "--numstat", "--format=" + FMT));
        cmd.addAll(Arrays.asList(diffArgs));
        if (stdinMode == null) cmd.add("HEAD");
        ProcessBuilder pb = new ProcessBuilder(cmd);
        Process p = pb.start();
        Thread e = new Thread(() -> { try { p.getErrorStream().transferTo(OutputStream.nullOutputStream()); } catch (Exception ignored) {} });
        e.setDaemon(true);
        e.start();
        return p;
    }

    static void check(Process p) throws Exception {
        int code = p.waitFor();
        if (code != 0) throw new IllegalStateException("git exit " + code);
    }

    static List<Cmt> gitlogParallel(Path repo, String[] diffArgs, int threads, int chunkSize) throws Exception {
        Process rl = new ProcessBuilder("git", "-C", repo.toString(), "rev-list", "--no-merges", "HEAD").start();
        List<String> shas = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(rl.getInputStream(), StandardCharsets.UTF_8))) {
            String l;
            while ((l = r.readLine()) != null) shas.add(l);
        }
        check(rl);
        int chunk = chunkSize > 0 ? chunkSize : (shas.size() + threads - 1) / threads;
        ExecutorService ex = Executors.newFixedThreadPool(threads);
        List<Future<List<Cmt>>> fs = new ArrayList<>();
        java.util.concurrent.ConcurrentLinkedQueue<String> timing = new java.util.concurrent.ConcurrentLinkedQueue<>();
        for (int i = 0; i < shas.size(); i += chunk) {
            List<String> part = shas.subList(i, Math.min(shas.size(), i + chunk));
            final int idx = i / chunk;
            fs.add(ex.submit(() -> {
                long c0 = System.nanoTime();
                Process p = start(repo, diffArgs, new String[0]);
                Thread w = new Thread(() -> {
                    try (var o = p.getOutputStream()) {
                        o.write((String.join("\n", part) + "\n").getBytes(StandardCharsets.US_ASCII));
                    } catch (Exception ignored) {}
                });
                w.start();
                List<Cmt> res = parse(new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8), 1 << 16));
                w.join();
                check(p);
                long nchg = 0; for (Cmt cm : res) nchg += cm.changes().size();
                timing.add(String.format("%08d CHUNK idx=%d ms=%d commits=%d changes=%d", (System.nanoTime() - c0) / 1_000_000, idx, (System.nanoTime() - c0) / 1_000_000, res.size(), nchg));
                return res;
            }));
        }
        List<Cmt> all = new ArrayList<>(shas.size());
        for (Future<List<Cmt>> f : fs) all.addAll(f.get());
        ex.shutdown();
        timing.stream().sorted(java.util.Comparator.reverseOrder()).limit(4).forEach(t -> System.out.println(t.substring(9)));
        return all;
    }

    static List<Cmt> parse(BufferedReader r) throws Exception {
        List<Cmt> all = new ArrayList<>();
        String line;
        String[] head = null;
        StringBuilder msg = null;
        List<Chg> cur = null;
        boolean inMsg = false;
        while ((line = r.readLine()) != null) {
            if (!line.isEmpty() && line.charAt(0) == '\u0001') {
                if (head != null) all.add(done(head, msg, cur));
                head = line.substring(1).split("\u0000", 7);
                msg = new StringBuilder(head.length > 6 ? head[6] : "");
                cur = new ArrayList<>();
                inMsg = true;
                int e = msg.indexOf("\u0002");
                if (e >= 0) { msg.setLength(e); inMsg = false; }
                continue;
            }
            if (inMsg) {
                int e = line.indexOf('\u0002');
                if (e >= 0) { msg.append('\n').append(line, 0, e); inMsg = false; }
                else msg.append('\n').append(line);
                continue;
            }
            if (line.isEmpty() || cur == null) continue;
            String[] t = line.split("\t", 3);
            if (t.length < 3) continue;
            boolean bin = t[0].equals("-");
            int ad = bin ? 0 : Integer.parseInt(t[0]);
            int de = bin ? 0 : Integer.parseInt(t[1]);
            String path = t[2];
            boolean ren = path.contains(" => ");
            if (ren) path = newPath(path);
            cur.add(new Chg(path, ad, de, bin, ren));
        }
        if (head != null) all.add(done(head, msg, cur));
        return all;
    }

    static Cmt done(String[] h, StringBuilder msg, List<Chg> cur) {
        return new Cmt(h[0], h[1], h[2], h[3], Long.parseLong(h[4]), h[5], msg.toString(), cur);
    }

    /** "a/{b => c}/d" and "a => b" forms of git numstat to the new path. */
    static String newPath(String p) {
        int o = p.indexOf('{');
        if (o < 0) return p.substring(p.indexOf(" => ") + 4);
        int c = p.indexOf('}', o);
        String inner = p.substring(o + 1, c);
        String neu = inner.substring(inner.indexOf(" => ") + 4);
        return (p.substring(0, o) + neu + p.substring(c + 1)).replace("//", "/");
    }

    // ---------------------------------------------------------------- JGit, parallel (same diff settings as the PoC reader)

    static List<Cmt> jgitParallel(Path repoPath, int threads) throws Exception {
        try (Repository repo = new FileRepositoryBuilder().setGitDir(new File(repoPath.toFile(), ".git")).build()) {
            List<ObjectId> ids = new ArrayList<>();
            try (RevWalk w = new RevWalk(repo)) {
                w.markStart(w.parseCommit(repo.resolve(Constants.HEAD)));
                w.setRevFilter(RevFilter.NO_MERGES);
                for (RevCommit c : w) ids.add(c.copy());
            }
            int chunk = (ids.size() + threads - 1) / threads;
            ExecutorService ex = Executors.newFixedThreadPool(threads);
            List<Future<List<Cmt>>> fs = new ArrayList<>();
            for (int i = 0; i < ids.size(); i += chunk) {
                List<ObjectId> part = ids.subList(i, Math.min(ids.size(), i + chunk));
                fs.add(ex.submit(() -> {
                    List<Cmt> res = new ArrayList<>(part.size());
                    try (RevWalk rw = new RevWalk(repo); DiffFormatter df = new DiffFormatter(DisabledOutputStream.INSTANCE)) {
                        df.setRepository(repo);
                        df.setDetectRenames(true);
                        for (ObjectId id : part) {
                            RevCommit c = rw.parseCommit(id);
                            RevCommit parent = c.getParentCount() == 0 ? null : rw.parseCommit(c.getParent(0));
                            List<Chg> chg = new ArrayList<>();
                            for (DiffEntry d : df.scan(parent == null ? null : parent.getTree(), c.getTree())) {
                                String np = DiffEntry.DEV_NULL.equals(d.getNewPath()) ? d.getOldPath() : d.getNewPath();
                                ObjectId oid = d.getNewId().toObjectId().equals(ObjectId.zeroId()) ? d.getOldId().toObjectId() : d.getNewId().toObjectId();
                                boolean bin = false;
                                if (!oid.equals(ObjectId.zeroId())) {
                                    try { bin = RawText.isBinary(repo.open(oid).getCachedBytes(4096)); } catch (Exception ignored) {}
                                }
                                int ad = 0, de = 0;
                                if (!bin) {
                                    try {
                                        for (Edit e : df.toFileHeader(d).toEditList()) { ad += e.getEndB() - e.getBeginB(); de += e.getEndA() - e.getBeginA(); }
                                    } catch (Exception ignored) {}
                                }
                                chg.add(new Chg(np, ad, de, bin, d.getChangeType() == DiffEntry.ChangeType.RENAME));
                            }
                            res.add(new Cmt(c.name(), c.getAuthorIdent().getName(), c.getAuthorIdent().getEmailAddress(),
                                    c.getCommitterIdent().getName(), c.getCommitTime(), "", c.getFullMessage(), chg));
                        }
                    }
                    return res;
                }));
            }
            List<Cmt> all = new ArrayList<>(ids.size());
            for (Future<List<Cmt>> f : fs) all.addAll(f.get());
            ex.shutdown();
            return all;
        }
    }
}
