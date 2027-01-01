import fs from "node:fs";
import path from "node:path";

/**
 * Lightweight file-backed JSON persistence for anonymous cloud sync,
 * usage metrics, and moderated community discussions.
 * Designed behind clean repository functions so Postgres/SQLite can replace it directly.
 */
export class NexoraStore {
  constructor(dataDir = process.env.DATA_DIR || path.resolve(process.cwd(), "data")) {
    this.dataDir = dataDir;
    this.filePath = path.join(dataDir, "nexora-store.json");
    this.state = {
      syncSnapshots: {},
      usage: { totalRequests: 0, byMode: {}, byProvider: {}, estimatedTokens: 0 },
      communityPosts: [],
      reports: [],
    };
    this.load();
  }

  load() {
    try {
      if (fs.existsSync(this.filePath)) {
        const parsed = JSON.parse(fs.readFileSync(this.filePath, "utf8"));
        this.state = { ...this.state, ...parsed };
      }
    } catch {
      // Keep clean default state if unreadable
    }
  }

  persist() {
    try {
      fs.mkdirSync(this.dataDir, { recursive: true });
      fs.writeFileSync(this.filePath, JSON.stringify(this.state, null, 2));
    } catch {
      // Non-fatal in read-only test containers
    }
  }

  saveSyncSnapshot(installationId, snapshot) {
    this.state.syncSnapshots[installationId] = {
      ...snapshot,
      updatedAtMs: Date.now(),
    };
    this.persist();
    return this.state.syncSnapshots[installationId];
  }

  getSyncSnapshot(installationId) {
    return this.state.syncSnapshots[installationId] || null;
  }

  recordUsage({ mode, provider, charsIn = 0, charsOut = 0 }) {
    const u = this.state.usage;
    u.totalRequests += 1;
    u.byMode[mode] = (u.byMode[mode] || 0) + 1;
    u.byProvider[provider] = (u.byProvider[provider] || 0) + 1;
    u.estimatedTokens += Math.ceil((charsIn + charsOut) / 4);
    this.persist();
  }

  getUsage() {
    return this.state.usage;
  }

  addCommunityPost(post) {
    this.state.communityPosts.unshift(post);
    if (this.state.communityPosts.length > 500) this.state.communityPosts.length = 500;
    this.persist();
    return post;
  }

  listCommunityPosts(roomId) {
    if (!roomId || roomId === "all") return this.state.communityPosts.filter((p) => !p.hidden);
    return this.state.communityPosts.filter((p) => p.roomId === roomId && !p.hidden);
  }

  addReport(report) {
    this.state.reports.push(report);
    const target = this.state.communityPosts.find((p) => p.id === report.postId);
    if (target) {
      target.reportCount = (target.reportCount || 0) + 1;
      if (target.reportCount >= 3) target.hidden = true;
    }
    this.persist();
    return report;
  }
}
