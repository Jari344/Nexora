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
    const prev = this.state.syncSnapshots[installationId] || {};
    const mergedJourneys = mergeLessonJourneys(prev.lessonJourneys, snapshot.lessonJourneys);
    this.state.syncSnapshots[installationId] = {
      ...prev,
      ...snapshot,
      completedLessons: Math.max(Number(prev.completedLessons) || 0, Number(snapshot.completedLessons) || 0),
      practiceAttempts: Math.max(Number(prev.practiceAttempts) || 0, Number(snapshot.practiceAttempts) || 0),
      notesCount: Math.max(Number(prev.notesCount) || 0, Number(snapshot.notesCount) || 0),
      xp: Math.max(Number(prev.xp) || 0, Number(snapshot.xp) || 0),
      level: Math.max(Number(prev.level) || 1, Number(snapshot.level) || 1),
      lessonJourneys: mergedJourneys,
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

function mergeLessonJourneys(prevList, nextList) {
  const map = new Map();
  for (const row of Array.isArray(prevList) ? prevList : []) {
    if (row?.lessonId) map.set(row.lessonId, row);
  }
  for (const row of Array.isArray(nextList) ? nextList : []) {
    if (!row?.lessonId) continue;
    const old = map.get(row.lessonId);
    if (!old) {
      map.set(row.lessonId, row);
      continue;
    }
    const learnCompleted = Boolean(old.learnCompleted || row.learnCompleted || old.completed || row.completed);
    const practiceCompleted = Boolean(old.practiceCompleted || row.practiceCompleted || old.completed || row.completed);
    const questionsCompleted = Boolean(old.questionsCompleted || row.questionsCompleted || old.completed || row.completed);
    const doubtsCompleted = Boolean(old.doubtsCompleted || row.doubtsCompleted || old.completed || row.completed);
    const completed = Boolean(old.completed || row.completed || (learnCompleted && practiceCompleted && questionsCompleted && doubtsCompleted));
    const currentStage = completed
      ? "COMPLETED"
      : questionsCompleted
        ? "DOUBTS"
        : practiceCompleted
          ? "QUESTIONS"
          : learnCompleted
            ? "PRACTICE"
            : "LEARN";
    map.set(row.lessonId, {
      ...old,
      ...row,
      completed,
      currentStage,
      learnCompleted,
      practiceCompleted,
      practiceAnswered: Math.max(Number(old.practiceAnswered) || 0, Number(row.practiceAnswered) || 0),
      practiceCorrect: Math.max(Number(old.practiceCorrect) || 0, Number(row.practiceCorrect) || 0),
      practiceBestScore: Math.max(Number(old.practiceBestScore) || 0, Number(row.practiceBestScore) || 0),
      questionsCompleted,
      questionsCorrect: Math.max(Number(old.questionsCorrect) || 0, Number(row.questionsCorrect) || 0),
      questionsTotal: Math.max(Number(old.questionsTotal) || 0, Number(row.questionsTotal) || 0),
      questionsBestScore: Math.max(Number(old.questionsBestScore) || 0, Number(row.questionsBestScore) || 0),
      doubtsCompleted,
      doubtsCount: Math.max(Number(old.doubtsCount) || 0, Number(row.doubtsCount) || 0),
      xpAwarded: Math.max(Number(old.xpAwarded) || 0, Number(row.xpAwarded) || 0),
      updatedAtMs: Math.max(Number(old.updatedAtMs) || 0, Number(row.updatedAtMs) || 0),
    });
  }
  return Array.from(map.values());
}
