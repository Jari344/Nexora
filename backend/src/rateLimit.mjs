export class SlidingWindowLimiter {
  constructor(maxRequests, windowMs) {
    this.maxRequests = Math.max(1, maxRequests);
    this.windowMs = Math.max(1000, windowMs);
    this.hits = new Map();
  }

  check(key, now = Date.now()) {
    const cutoff = now - this.windowMs;
    const prev = this.hits.get(key) || [];
    const recent = prev.filter((t) => t > cutoff);
    if (recent.length >= this.maxRequests) {
      this.hits.set(key, recent);
      return { allowed: false, retryAfterSec: Math.ceil((recent[0] + this.windowMs - now) / 1000) };
    }
    recent.push(now);
    this.hits.set(key, recent);
    // Periodic bound to prevent unbounded map growth
    if (this.hits.size > 5000) {
      for (const [k, list] of this.hits.entries()) {
        if (!list.some((t) => t > cutoff)) this.hits.delete(k);
      }
    }
    return { allowed: true, remaining: this.maxRequests - recent.length };
  }
}
