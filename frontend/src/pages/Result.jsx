import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { interviewAPI } from '../services/api';
import ScoreCard from '../components/ScoreCard';
import Card from '../components/Card';
import Button from '../components/Button';

const Result = () => {
  const { id } = useParams();
  const navigate = useNavigate();
  const [details, setDetails] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    const fetchInterview = async () => {
      try {
        const response = await interviewAPI.getById(id);
        setDetails(response.data);
      } catch (err) {
        console.error('Error fetching interview:', err);
        setError('Could not load interview report. Please check if the interview exists.');
      } finally {
        setLoading(false);
      }
    };

    fetchInterview();
  }, [id]);

  const handleDownloadMarkdown = () => {
    if (!details) return;
    const interview = details.interview || details;
    const questions = details.questions || [];
    const answers = details.answers || [];
    const answerByQ = Object.fromEntries(answers.map((a) => [a.questionId, a]));

    const lines = [
      `# AI Mock Interview Report — ${interview.targetRole || 'Interview'}`,
      interview.targetCompany ? `Company: ${interview.targetCompany}` : '',
      `Level: ${interview.experienceLevel || 'Mid-Level'} | Type: ${interview.interviewType || 'Mixed'} | Difficulty: ${interview.difficulty || 'Medium'}`,
      '',
      `## Scores`,
      `- Overall: ${interview.overallScore ?? 0}%`,
      `- Technical: ${interview.technicalScore ?? 0}%`,
      `- Communication: ${interview.communicationScore ?? 0}%`,
      `- Resume/JD Relevance: ${interview.relevanceScore ?? 0}%`,
      '',
      `## Summary Feedback`,
      interview.feedback || 'No feedback available yet.',
      '',
      `## Strengths`,
      ...(interview.strengths || []).map((s) => `- ${s}`),
      '',
      `## Areas to Improve`,
      ...(interview.areasToImprove || []).map((s) => `- ${s}`),
      '',
      `## Question-by-Question Review`,
      ...questions.flatMap((q, i) => {
        const a = answerByQ[q.id];
        return [
          `### Q${i + 1} (${q.difficulty || 'Medium'} • ${q.category || 'Interview'}): ${q.questionText}`,
          `Answer: ${a?.answerText || '_Skipped_'}`,
          a ? `Score: ${a.score}% — ${a.feedback}` : '',
          q.sampleAnswer ? `Sample Ideal Answer: ${q.sampleAnswer}` : '',
          '',
        ];
      }),
    ];

    const blob = new Blob([lines.filter((l) => l !== undefined).join('\n')], { type: 'text/markdown' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `interview-report-${id}.md`;
    link.click();
    URL.revokeObjectURL(url);
  };

  if (loading) {
    return (
      <div className="flex items-center justify-center min-h-screen">
        <div className="text-xl text-gray-600">Loading interview report...</div>
      </div>
    );
  }

  if (error || !details) {
    return (
      <div className="flex flex-col items-center justify-center min-h-screen px-4">
        <p className="text-lg text-gray-700 mb-4">{error || 'Report not found.'}</p>
        <Button onClick={() => navigate('/dashboard')}>Back to Dashboard</Button>
      </div>
    );
  }

  const interview = details.interview || details;
  const questions = details.questions || [];
  const answers = details.answers || [];
  const answerByQuestionId = Object.fromEntries(answers.map((a) => [a.questionId, a]));
  const aiEnabled = Boolean(details.aiEnabled);

  return (
    <div className="min-h-screen bg-slate-50 p-6 md:p-8">
      <div className="max-w-5xl mx-auto">
        <div className="flex flex-wrap justify-between items-center gap-4 mb-8">
          <div>
            <div className="flex items-center space-x-3">
              <h1 className="text-3xl font-bold text-slate-800">Interview Report</h1>
              <span className="bg-gradient-to-r from-purple-500 to-indigo-500 text-white px-3 py-1 rounded-full text-xs font-semibold">
                {aiEnabled ? 'AI Evaluated' : 'Smart Rubric Evaluated'}
              </span>
            </div>
            <p className="text-slate-600 mt-1">
              {interview.targetRole}
              {interview.targetCompany ? ` • ${interview.targetCompany}` : ''} • {interview.experienceLevel || 'Mid-Level'} •{' '}
              {answers.length}/{questions.length} answered
            </p>
          </div>
          <div className="flex flex-wrap gap-2 print:hidden">
            <Button onClick={handleDownloadMarkdown} variant="secondary" className="py-2 px-4 text-sm">
              ⬇ Export Markdown
            </Button>
            <Button onClick={() => window.print()} variant="secondary" className="py-2 px-4 text-sm">
              🖨 Print / PDF
            </Button>
            <Button onClick={() => navigate('/dashboard')} variant="secondary" className="py-2 px-4 text-sm">
              Dashboard
            </Button>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5 mb-8">
          <ScoreCard label="Overall Score" score={interview.overallScore || 0} color="indigo" />
          <ScoreCard label="Technical Depth" score={interview.technicalScore || 0} color="green" />
          <ScoreCard label="Communication" score={interview.communicationScore || 0} color="blue" />
          <ScoreCard label="Resume/JD Fit" score={interview.relevanceScore || 0} color="purple" />
        </div>

        {interview.tailoredWithResume && (
          <Card title="Resume & Job Description Alignment" className="mb-6">
            <div className="flex items-center justify-between mb-4">
              <span className="text-sm text-gray-600">Pre-Interview Resume–JD Match Score</span>
              <span className="text-lg font-bold text-indigo-700">{interview.resumeMatchScore || 0}%</span>
            </div>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <div>
                <h4 className="text-xs font-bold uppercase text-emerald-700 mb-2">Matched Skills</h4>
                <div className="flex flex-wrap gap-1.5">
                  {(interview.matchedSkills?.length ? interview.matchedSkills : ['General engineering skills']).map((s, i) => (
                    <span key={i} className="text-xs bg-emerald-100 text-emerald-800 px-2.5 py-1 rounded-full">
                      ✓ {s}
                    </span>
                  ))}
                </div>
              </div>
              <div>
                <h4 className="text-xs font-bold uppercase text-amber-700 mb-2">JD Skill Gaps Probed</h4>
                <div className="flex flex-wrap gap-1.5">
                  {(interview.gapSkills?.length ? interview.gapSkills : ['No critical gaps']).map((s, i) => (
                    <span key={i} className="text-xs bg-amber-100 text-amber-800 px-2.5 py-1 rounded-full">
                      ⚡ {s}
                    </span>
                  ))}
                </div>
              </div>
            </div>
          </Card>
        )}

        <Card title="Executive Feedback" className="mb-6">
          <p className="text-gray-700 leading-relaxed mb-5">
            {interview.feedback || 'Complete questions in this interview to generate personalized summary feedback.'}
          </p>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div className="bg-emerald-50 p-4 rounded-lg border border-emerald-100">
              <h4 className="font-semibold text-emerald-900 mb-2">Strengths</h4>
              <ul className="text-sm text-emerald-800 space-y-1.5">
                {(interview.strengths?.length ? interview.strengths : ['Completed tailored practice prompts']).map((item, idx) => (
                  <li key={idx}>• {item}</li>
                ))}
              </ul>
            </div>
            <div className="bg-amber-50 p-4 rounded-lg border border-amber-100">
              <h4 className="font-semibold text-amber-900 mb-2">Next Areas to Improve</h4>
              <ul className="text-sm text-amber-800 space-y-1.5">
                {(interview.areasToImprove?.length ? interview.areasToImprove : ['Submit answers to unlock targeted coaching']).map((item, idx) => (
                  <li key={idx}>• {item}</li>
                ))}
              </ul>
            </div>
          </div>
        </Card>

        <Card title="Question-by-Question Review" className="mb-8">
          <div className="space-y-4">
            {questions.map((q, idx) => {
              const a = answerByQuestionId[q.id];
              return (
                <div key={q.id || idx} className="p-4 rounded-xl border border-slate-200 bg-slate-50/60">
                  <div className="flex flex-wrap justify-between items-center gap-2 mb-2">
                    <div className="flex items-center gap-2">
                      <span className="font-bold text-indigo-700">Q{idx + 1}</span>
                      {q.focusSource && (
                        <span className="text-xs bg-indigo-100 text-indigo-800 px-2 py-0.5 rounded-full font-medium">
                          {q.focusSource}
                        </span>
                      )}
                    </div>
                    {a ? (
                      <span className="text-sm font-bold text-emerald-700 bg-emerald-100 px-3 py-0.5 rounded-full">
                        {a.score}/100
                      </span>
                    ) : (
                      <span className="text-xs font-medium text-gray-500 bg-gray-200 px-2.5 py-0.5 rounded-full">
                        Skipped
                      </span>
                    )}
                  </div>
                  <p className="font-semibold text-gray-800 mb-2">{q.questionText}</p>
                  {a && (
                    <>
                      <p className="text-sm text-gray-600 bg-white p-3 rounded-lg border border-slate-200 mb-2">
                        <strong className="text-gray-800">Your Answer:</strong> {a.answerText}
                      </p>
                      <p className="text-sm text-emerald-800 mb-2">
                        <strong>Feedback:</strong> {a.feedback} {a.assessment}
                      </p>
                    </>
                  )}
                  {q.sampleAnswer && (
                    <details className="mt-2">
                      <summary className="cursor-pointer text-xs font-semibold text-indigo-600 hover:text-indigo-800">
                        📖 View Sample Ideal Answer
                      </summary>
                      <p className="mt-2 text-sm text-slate-700 bg-indigo-50/70 p-3 rounded-lg border border-indigo-100">
                        {q.sampleAnswer}
                      </p>
                    </details>
                  )}
                </div>
              );
            })}
          </div>
        </Card>

        <div className="flex flex-wrap gap-4 print:hidden">
          <Button onClick={() => navigate('/interview-setup')} className="flex-1">
            🚀 Start New Tailored Interview
          </Button>
          {interview.status !== 'COMPLETED' && (
            <Button onClick={() => navigate(`/interview/${id}`)} variant="secondary" className="flex-1">
              Resume This Interview
            </Button>
          )}
        </div>
      </div>
    </div>
  );
};

export default Result;
