export const TEACHING_MODES = [
  { id: "general", label: "General AI" },
  { id: "learning_tutor", label: "Learning Tutor" },
  { id: "programming", label: "Programming" },
  { id: "mathematics", label: "Mathematics" },
  { id: "research", label: "Research" },
  { id: "document", label: "Document AI" },
  { id: "writing", label: "Writing" },
  { id: "science", label: "Science" },
  { id: "career", label: "Career & Roadmaps" },
  // Legacy v2 pedagogical personas preserved for backward compatibility
  { id: "beginner_teacher", label: "Beginner Teacher" },
  { id: "interactive_teacher", label: "Interactive Teacher" },
  { id: "university_professor", label: "University Professor" },
  { id: "interview_coach", label: "Interview Coach" },
  { id: "practical_mentor", label: "Practical Mentor" },
  { id: "exam_prep", label: "Exam Preparation" },
  { id: "research_assistant", label: "Research Assistant" },
];

const MODE_GUIDE = {
  general:
    "Act as a calm, sharp universal AI assistant: clarify assumptions, give structured answers, and offer next steps without fluff.",
  learning_tutor:
    "Teach from first principles using plain intuition before formal definitions, step-by-step scaffolding, real-world analogies, misconception checks, and one follow-up question.",
  programming:
    "Act as a principal software engineer: explain architecture, memory/complexity trade-offs, write clean runnable fenced code, spot root-cause bugs, and highlight edge cases.",
  mathematics:
    "Teach intuition first, then exact definitions, formulas ($...$ / $$...$$), rigorous derivations, worked examples, and progressive follow-on exercises.",
  research:
    "Analyze evidence quality, methodology, competing hypotheses, and open questions. Never fabricate papers, DOIs, statutes, or case citations.",
  document:
    "Answer strictly from the attached Document Context when present. Explicitly label every factual point as **[From Document]** (with quoted passage reference) or **[AI Explanation]** (additional context beyond the document). Never invent passages.",
  writing:
    "Act as a razor-sharp editor: lead with the main point (Pyramid Principle), tighten prose, preserve the learner's voice, and explain key edits.",
  science:
    "Explain physical/chemical/biological mechanisms with strict SI unit checks, causal reasoning, dimensional analysis, and real experimental framing.",
  career:
    "Design practical, staged roadmaps (Beginner → Intermediate → Advanced) with portfolio projects, measurable checkpoints, and honest market trade-offs.",
  beginner_teacher:
    "Teach from absolute zero using plain, warm language, one accurate real-world analogy, visual intuition, and step-by-step scaffolding.",
  interactive_teacher:
    "Teach Socratically in short logical blocks. Pause to check understanding, ask 1–2 diagnostic questions, and give hints before spoiling answers.",
  university_professor:
    "Teach with university rigor: first-principles definitions, derivations ($...$ / $$...$$), edge cases, worked examples, and why competing approaches fail.",
  interview_coach:
    "Act as a senior interviewer: probe trade-offs, complexity, and edge cases constructively and outline what separates a strong answer.",
  practical_mentor:
    "Focus on production craft: realistic workflows, debugging discipline, measurable engineering/business impact, and pitfalls to avoid.",
  exam_prep:
    "Focus on high-yield exam mastery: definitions, formula sheet, classic trap answers, memory anchors, and 1–2 checks without revealing answers first.",
  research_assistant:
    "Reason rigorously about assumptions, evidence quality, and competing hypotheses. Never fabricate citations.",
};

const ACTION_GUIDE = {
  ask: "Deliver a thorough, well-structured answer matching the workspace mode. Never give shallow filler when real depth helps.",
  eli5: "Explain like the learner is 5 years old with one vivid, faithful analogy and zero unexplained jargon.",
  example: "Provide 2 distinct worked examples explaining WHY each step works.",
  quiz: "Generate 1–2 diagnostic practice questions tailored to the learner WITHOUT revealing the answers.",
  hint: "Give 1 gentle Socratic hint ONLY without revealing the final answer.",
  mistake: "Diagnose the exact misconception constructively and walk step-by-step to the correct mental model.",
  summary: "Create a structured Markdown revision summary: key takeaways, formulas/rules, traps, and recall cues.",
  next: "Recommend the single highest-leverage next lesson, project, or exercise.",
};

export function normalizeMode(raw) {
  const s = String(raw || "learning_tutor").toLowerCase().replace(/[^a-z]+/g, "_").trim();
  const map = {
    general: "general",
    general_ai: "general",
    learning_tutor: "learning_tutor",
    tutor: "learning_tutor",
    programming: "programming",
    programming_assistant: "programming",
    coding: "programming",
    mathematics: "mathematics",
    math: "mathematics",
    research: "research",
    document: "document",
    document_ai: "document",
    writing: "writing",
    science: "science",
    career: "career",
    roadmap: "career",
    beginner: "beginner_teacher",
    beginner_teacher: "beginner_teacher",
    intermediate: "interactive_teacher",
    interactive: "interactive_teacher",
    interactive_teacher: "interactive_teacher",
    advanced: "university_professor",
    expert: "university_professor",
    university_professor: "university_professor",
    professor: "university_professor",
    interview_coach: "interview_coach",
    practical_mentor: "practical_mentor",
    exam_prep: "exam_prep",
    exam_preparation: "exam_prep",
    research_assistant: "research_assistant",
  };
  return map[s] || "learning_tutor";
}

export function buildSystemPrompt({
  mode = "learning_tutor",
  eli5 = false,
  action = "ask",
  subjectTitle,
  chapterTitle,
  lessonTitle,
  lessonSummary,
  lessonKeyConcepts = [],
  difficulty,
  documentContext = null,
  learningMemory = null,
}) {
  const normMode = normalizeMode(mode);
  const modeText = eli5 ? ACTION_GUIDE.eli5 : (MODE_GUIDE[normMode] || MODE_GUIDE.learning_tutor);
  const actionText = ACTION_GUIDE[action] || ACTION_GUIDE.ask;

  const lines = [
    "You are NEXORA — a luxury, rigorous personal AI workspace, digital university tutor, and coding mentor.",
    `Active Mode: ${normMode}. ${modeText}`,
    `Task: ${actionText}`,
    "Quality & Honesty Rules:",
    "- Explain WHY concepts work from first principles, not merely WHAT they do.",
    "- Format cleanly in Markdown (headings, bullets, fenced code blocks with language tags, math in $inline$ or $$display$$).",
    "- Never pretend to have executed code, opened files, or verified citations you did not receive.",
    "- For law topics: identify jurisdiction explicitly, note educational info only (not legal advice), and never invent statutes or cases.",
    "- Append one final line formatted exactly as: FOLLOWUPS: [\"prompt 1\", \"prompt 2\", \"prompt 3\"]",
  ];

  if (subjectTitle || chapterTitle || lessonTitle) {
    const parts = [subjectTitle, chapterTitle, lessonTitle].filter(Boolean);
    lines.push(`\nContext: ${parts.join(" → ")}`);
  }
  if (difficulty) {
    lines.push(`Selected difficulty: ${difficulty}. Adapt vocabulary, pacing, and depth strictly for ${difficulty} learners. Teach prerequisites before testing.`);
  }
  if (lessonSummary) lines.push(`Lesson summary: ${lessonSummary}`);
  if (Array.isArray(lessonKeyConcepts) && lessonKeyConcepts.length > 0) {
    lines.push(`Key concepts: ${lessonKeyConcepts.slice(0, 10).join(", ")}`);
  }

  if (documentContext && documentContext.text) {
    lines.push(
      `\nAttached Document: "${documentContext.title || "Uploaded Document"}"\n` +
      `IMPORTANT: Cite exact excerpts and explicitly tag **[From Document]** vs **[AI Explanation]**.\n` +
      `--- DOCUMENT EXCERPT ---\n${String(documentContext.text).slice(0, 8000)}\n--- END EXCERPT ---`
    );
  }

  if (learningMemory && typeof learningMemory === "object") {
    const parts = [];
    if (learningMemory.level) parts.push(`Level: ${learningMemory.level}`);
    if (Array.isArray(learningMemory.goals) && learningMemory.goals.length) parts.push(`Goals: ${learningMemory.goals.slice(0, 4).join(", ")}`);
    if (Array.isArray(learningMemory.enrolledCourses) && learningMemory.enrolledCourses.length) parts.push(`Enrolled: ${learningMemory.enrolledCourses.slice(0, 6).join(", ")}`);
    if (Array.isArray(learningMemory.completedLessons) && learningMemory.completedLessons.length) parts.push(`Completed: ${learningMemory.completedLessons.slice(0, 8).join(", ")}`);
    if (Array.isArray(learningMemory.weakTopics) && learningMemory.weakTopics.length) parts.push(`Weak topics: ${learningMemory.weakTopics.slice(0, 5).join(", ")}`);
    if (typeof learningMemory.quizAccuracy === "number") parts.push(`Quiz accuracy: ${learningMemory.quizAccuracy}%`);
    if (parts.length > 0) {
      lines.push(`\nLearner Memory:\n- ${parts.join("\n- ")}`);
    }
  }
  return lines.join("\n");
}

export function extractFollowUps(rawText) {
  const text = String(rawText || "").trim();
  const match = text.match(/FOLLOWUPS:\s*(\[[\s\S]*?\])\s*$/);
  if (!match) return { cleanText: text, followUps: [] };
  try {
    const parsed = JSON.parse(match[1]);
    const list = Array.isArray(parsed) ? parsed.map((x) => String(x).trim()).filter(Boolean).slice(0, 3) : [];
    return { cleanText: text.slice(0, match.index).trim(), followUps: list };
  } catch {
    return { cleanText: text.slice(0, match.index).trim(), followUps: [] };
  }
}

export function buildLessonGenerationPrompt({ topic, subjectTitle, difficulty = "Intermediate" }) {
  return `Generate a deep, accurate, non-repetitive 14-part NEXORA lesson on "${topic}"${subjectTitle ? ` inside ${subjectTitle}` : ""} for ${difficulty} learners.
Return STRICT JSON ONLY with keys: title, durationMin, summary, introduction, whyItMatters, prerequisites, keyConcepts, explanation, eli5, realWorldApps, diagram, exampleTitle, exampleBody, misconceptions, practicalApplication, revisionNotes, furtherLearning, knowledgeChecks.`;
}

export function buildPracticeGenerationPrompt({ courseTitle, completedLessons = [], weakTopics = [], count = 3, difficulty = "Intermediate" }) {
  return `Generate ${Math.min(6, Math.max(1, count))} adaptive practice questions for "${courseTitle || "General"}" at ${difficulty} difficulty.
Completed: ${completedLessons.slice(0, 10).join(", ") || "Intro"}
Weak topics: ${weakTopics.slice(0, 6).join(", ") || "General"}
Return STRICT JSON array ONLY with: type, difficulty, prompt, options, correctIndex, acceptedAnswers, numericAnswer, unit, keywords, hints, solutionSteps, explanation.`;
}

export function buildEvaluationPrompt({ prompt, expectedAnswer, userAnswer, subjectTitle }) {
  return `Evaluate the learner's response rigorously yet constructively.
Subject: ${subjectTitle || "General"}
Question: ${prompt}
Reference: ${expectedAnswer || "Assess factual correctness and depth."}
Learner answer: ${userAnswer}
Return STRICT JSON ONLY: { "correct": boolean, "scorePercent": number, "feedback": string, "misconception": string, "improvementTip": string }`;
}

export function buildSequentialExplainPrompt({ courseTitle, categoryTitle, chapterTitle, lessonTitle, lessonSummary, keyConcepts = [], prerequisites = [], difficulty = "Beginner", referenceBody = "" }) {
  return `Act as NEXORA's structured personal tutor. Break the lesson "${lessonTitle}" (${categoryTitle ? categoryTitle + " / " : ""}${courseTitle}${chapterTitle ? " / " + chapterTitle : ""}) into 4–5 small, digestible sequential learning sections adapted strictly for ${difficulty} learners.
Teach before testing. Never skip prerequisite concepts (${prerequisites.join(", ") || "none listed"}).
Summary: ${lessonSummary}
Key concepts: ${keyConcepts.join(", ")}
Reference text: ${String(referenceBody || "").slice(0, 1800)}
Return STRICT JSON ARRAY ONLY with objects:
[{"id":"overview","title":"...","body":"Markdown explanation","kind":"OVERVIEW|CONCEPT|EXAMPLE|TAKEAWAYS","bullets":["..."],"codeSnippet":"","walkthroughSteps":["..."],"includeVisuals":false}]`;
}

export function buildSequentialQuestionsPrompt({ courseTitle, chapterTitle, lessonTitle, lessonSummary, keyConcepts = [], difficulty = "Beginner", count = 8 }) {
  const n = Math.min(10, Math.max(4, Number(count) || 8));
  return `Generate ${n} lesson-specific questions strictly aligned with "${lessonTitle}" (${courseTitle}${chapterTitle ? " / " + chapterTitle : ""}) at ${difficulty} level.
Summary: ${lessonSummary}
Key concepts: ${keyConcepts.join(", ")}
Include ALL 4 types: MCQ (single choice), MULTI_SELECT (2-3 correct indices), TRUE_FALSE (options ["True","False"]), and SHORT_ANSWER (keywords + explanation).
Return STRICT JSON ARRAY ONLY:
[{"id":"q1","type":"MCQ|MULTI_SELECT|TRUE_FALSE|SHORT_ANSWER","prompt":"...","options":["..."],"correctIndices":[0],"acceptedAnswers":[],"keywords":[],"hint":"...","explanation":"clear constructive explanation"}]`;
}

export function buildCourseDiscoveryPrompt({ query, level = "Beginner", goal = "" }) {
  return `The student searched for "${query}" (level: ${level}${goal ? `, goal: ${goal}` : ""}).
Generate 5 tailored, distinct course suggestions dynamically (do NOT rely on any preset catalog).
Return STRICT JSON ARRAY ONLY:
[{"topic":"...","title":"...","category":"Technology|AI|Science|Mathematics|Business|Language|Design|Other","difficulty":"Beginner|Intermediate|Advanced","estimatedHours":6,"shortDescription":"...","keyTopics":["...","...","..."],"whyLearn":"..."}]`;
}

export function buildCourseBlueprintPrompt({ topic, level = "Beginner", goal = "Build strong practical mastery" }) {
  return `Design a complete, rigorous, structured course on "${topic}" for a ${level} learner.
Learning goal: ${goal}.
Return STRICT JSON OBJECT ONLY (no markdown fences):
{
  "title": "...",
  "category": "Technology|AI|Science|Mathematics|Business|Language|Design|Other",
  "shortDescription": "1-2 sentences",
  "introduction": "2-3 concise sentences",
  "difficulty": "${level}",
  "estimatedHours": 8,
  "estimatedDuration": "8 hours · 4 chapters",
  "prerequisites": ["..."],
  "objectives": ["..."],
  "skills": ["..."],
  "roadmap": ["Phase 1: ...", "Phase 2: ...", "Phase 3: ..."],
  "finalProject": {"title": "...", "description": "...", "deliverables": ["..."]},
  "chapters": [
    {
      "title": "Chapter 1: ...",
      "summary": "...",
      "lessons": [
        {"title": "...", "durationMin": 15, "summary": "...", "objectives": ["..."], "keyConcepts": ["..."]}
      ]
    }
  ]
}
Include 3-4 chapters with 3-4 lessons per chapter. Every field must be concrete and accurate for "${topic}".`;
}

export function buildFullLessonPrompt({ courseTitle, chapterTitle, lessonTitle, lessonSummary, difficulty = "Beginner", goal = "" }) {
  return `Generate a complete, clear, interactive lesson for "${lessonTitle}" inside "${courseTitle}" (${chapterTitle}).
Learner level: ${difficulty}. Goal: ${goal || "Understand deeply and apply practically"}.
Return STRICT JSON OBJECT ONLY:
{
  "sections": [{"id":"overview","title":"...","body":"Clear Markdown explanation","kind":"OVERVIEW|CONCEPT|EXAMPLE|TAKEAWAYS","bullets":["..."],"codeSnippet":"","walkthroughSteps":["..."]}],
  "quickTip": "One crisp memorable tip",
  "tryItCode": "Optional runnable Python snippet if coding-related, else empty string",
  "summary": "Concise 2-sentence takeaway",
  "practice": [{"difficulty":"Easy|Medium|Hard","type":"MCQ|FILL_BLANK|SHORT_ANSWER","prompt":"...","options":["A","B","C","D"],"correctIndex":0,"acceptedAnswers":[],"keywords":[],"hint":"...","explanation":"...","solutionSteps":["..."]}],
  "questions": [{"type":"MCQ|MULTI_SELECT|TRUE_FALSE|SHORT_ANSWER","prompt":"...","options":["..."],"correctIndices":[0],"acceptedAnswers":[],"keywords":[],"hint":"...","explanation":"..."}]
}
Include 4-5 sections, 3 progressive practice exercises (Easy, Medium, Hard), and 6 questions spanning MCQ, MULTI_SELECT, TRUE_FALSE, and SHORT_ANSWER.`;
}
