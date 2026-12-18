import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { interviewAPI, questionAPI } from '../services/api';
import QuestionCard from '../components/QuestionCard';
import Button from '../components/Button';

const formatTime = (seconds) => {
  const mins = Math.floor(seconds / 60);
  const secs = seconds % 60;
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
};

const Interview = () => {
  const { id } = useParams();
  const navigate = useNavigate();
  const [questions, setQuestions] = useState([]);
  const [interview, setInterview] = useState(null);
  const [answersByQuestionId, setAnswersByQuestionId] = useState({});
  const [currentQuestionIndex, setCurrentQuestionIndex] = useState(0);
  const [answer, setAnswer] = useState('');
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [completing, setCompleting] = useState(false);
  const [feedback, setFeedback] = useState(null);
  const [aiEnabled, setAiEnabled] = useState(false);
  const [hintData, setHintData] = useState(null);
  const [loadingHint, setLoadingHint] = useState(false);
  const [sampleAnswerData, setSampleAnswerData] = useState(null);
  const [loadingSample, setLoadingSample] = useState(false);
  const [elapsedSeconds, setElapsedSeconds] = useState(0);
  const [error, setError] = useState('');

  useEffect(() => {
    const fetchQuestions = async () => {
      try {
        const response = await interviewAPI.getQuestions(id);
        const fetchedQuestions = response.data.questions || [];
        const fetchedAnswers = response.data.answers || [];
        const answerMap = {};
        fetchedAnswers.forEach((a) => {
          if (a.questionId) {
            answerMap[a.questionId] = a;
          }
        });
        setQuestions(fetchedQuestions);
        setInterview(response.data.interview || null);
        setAnswersByQuestionId(answerMap);
        setAiEnabled(Boolean(response.data.aiEnabled));

        // Restore first unanswered question if resuming
        const firstUnanswered = fetchedQuestions.findIndex((q) => !answerMap[q.id]);
        const startIdx = firstUnanswered >= 0 ? firstUnanswered : 0;
        setCurrentQuestionIndex(startIdx);
        const existing = fetchedQuestions[startIdx] ? answerMap[fetchedQuestions[startIdx].id] : null;
        if (existing) {
          setAnswer(existing.answerText || '');
          setFeedback(existing);
        }
      } catch (err) {
        console.error('Error fetching questions:', err);
        setError('Could not load interview questions. Check that the backend is running.');
      } finally {
        setLoading(false);
      }
    };

    fetchQuestions();
  }, [id]);

  useEffect(() => {
    const timer = setInterval(() => {
      setElapsedSeconds((prev) => prev + 1);
    }, 1000);
    return () => clearInterval(timer);
  }, [currentQuestionIndex]);

  const selectQuestion = (index) => {
    const targetQ = questions[index];
    const saved = targetQ ? answersByQuestionId[targetQ.id] : null;
    setCurrentQuestionIndex(index);
    setAnswer(saved?.answerText || '');
    setFeedback(saved || null);
    setHintData(null);
    setSampleAnswerData(null);
    setElapsedSeconds(0);
    setError('');
  };

  const handleSubmitAnswer = async () => {
    if (!answer.trim()) return;
    setSubmitting(true);
    setError('');

    try {
      const currentQuestion = questions[currentQuestionIndex];
      const response = await questionAPI.submitAnswer(currentQuestion.id, {
        answerText: answer,
        timeSpentSeconds: elapsedSeconds,
      });
      setFeedback(response.data);
      setAnswersByQuestionId((prev) => ({
        ...prev,
        [currentQuestion.id]: response.data,
      }));
      setQuestions((prev) =>
        prev.map((q) => (q.id === currentQuestion.id ? { ...q, answered: true } : q))
      );
    } catch (err) {
      console.error('Error submitting answer:', err);
      setError('Failed to submit answer. Please try again.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleFinishInterview = async () => {
    setCompleting(true);
    try {
      await interviewAPI.complete(id);
    } catch {
      // Navigate to result even if complete call fails; Result page aggregates gracefully
    } finally {
      setCompleting(false);
      navigate(`/result/${id}`);
    }
  };

  const handleNextQuestion = () => {
    if (currentQuestionIndex < questions.length - 1) {
      selectQuestion(currentQuestionIndex + 1);
    } else {
      handleFinishInterview();
    }
  };

  const handleGetHint = async () => {
    if (hintData) {
      setHintData(null);
      return;
    }
    const currentQuestion = questions[currentQuestionIndex];
    setLoadingHint(true);
    try {
      const response = await questionAPI.getHint(currentQuestion.id);
      setHintData(response.data);
    } catch {
      setHintData({
        hint: currentQuestion.hint || 'Use STAR or concrete architectural tradeoffs with measurable impact.',
        expectedPoints: currentQuestion.expectedPoints || [],
      });
    } finally {
      setLoadingHint(false);
    }
  };

  const handleGetSampleAnswer = async () => {
    if (sampleAnswerData) {
      setSampleAnswerData(null);
      return;
    }
    const currentQuestion = questions[currentQuestionIndex];
    setLoadingSample(true);
    try {
      const response = await questionAPI.getSampleAnswer(currentQuestion.id);
      setSampleAnswerData(response.data);
    } catch {
      setSampleAnswerData({
        sampleAnswer:
          currentQuestion.sampleAnswer ||
          'Start with a clear summary, walk through your concrete actions or tradeoffs from a real project, and end with measurable results.',
        expectedPoints: currentQuestion.expectedPoints || [],
      });
    } finally {
      setLoadingSample(false);
    }
  };

  if (loading) {
    return (
      <div className="flex items-center justify-center min-h-screen animate-fade-in">
        <div className="text-center">
          <div className="text-6xl mb-4 animate-bounce">🤖</div>
          <div className="text-xl text-gray-600 font-medium">Loading tailored interview...</div>
        </div>
      </div>
    );
  }

  if (questions.length === 0) {
    return (
      <div className="flex items-center justify-center min-h-screen animate-fade-in">
        <div className="text-center">
          <div className="text-6xl mb-4">📭</div>
          <div className="text-xl text-gray-600 mb-4">{error || 'No questions found for this interview.'}</div>
          <Button onClick={() => navigate('/interview-setup')}>Start New Interview</Button>
        </div>
      </div>
    );
  }

  const currentQuestion = questions[currentQuestionIndex];
  const answeredCount = Object.keys(answersByQuestionId).length;
  const wordCount = answer.trim() ? answer.trim().split(/\s+/).length : 0;

  return (
    <div className="min-h-screen bg-slate-50 p-4 md:p-8">
      <div className="max-w-4xl mx-auto">
        <div className="flex flex-wrap justify-between items-center gap-3 mb-6">
          <div>
            <div className="flex items-center space-x-3">
              <h1 className="text-2xl md:text-3xl font-bold text-slate-800">
                {interview?.targetRole || 'AI Mock Interview'}
              </h1>
              <span
                className={`px-3 py-1 rounded-full text-xs font-semibold ${
                  aiEnabled
                    ? 'bg-gradient-to-r from-purple-500 to-indigo-500 text-white'
                    : 'bg-indigo-100 text-indigo-800'
                }`}
              >
                {aiEnabled ? '✨ OpenAI Live' : '🎯 Smart Rubric Mode'}
              </span>
            </div>
            {interview?.targetCompany && (
              <p className="text-sm text-slate-500 mt-0.5">
                Target: {interview.targetCompany} • {interview.experienceLevel}
              </p>
            )}
          </div>
          <div className="flex items-center gap-3">
            <Button
              variant="secondary"
              onClick={handleFinishInterview}
              disabled={completing}
              className="py-2 px-4 text-sm"
            >
              {completing ? 'Generating Report...' : 'Finish & View Report'}
            </Button>
            <button
              onClick={() => navigate('/dashboard')}
              className="text-sm text-slate-600 hover:text-slate-900 font-medium"
            >
              Exit
            </button>
          </div>
        </div>

        {/* Question Stepper + Progress */}
        <div className="bg-white rounded-xl shadow-sm border border-gray-100 p-4 mb-6">
          <div className="flex justify-between items-center text-sm text-gray-600 mb-2">
            <span>
              Answered: <strong>{answeredCount}</strong> / {questions.length}
            </span>
            <span className="font-mono text-indigo-700 font-semibold">
              ⏱ {formatTime(elapsedSeconds)}
            </span>
          </div>
          <div className="w-full bg-gray-200 rounded-full h-2 mb-3">
            <div
              className="bg-gradient-to-r from-indigo-500 to-purple-500 h-2 rounded-full transition-all duration-300"
              style={{ width: `${(answeredCount / questions.length) * 100}%` }}
            />
          </div>
          <div className="flex flex-wrap gap-2">
            {questions.map((q, idx) => {
              const isCurrent = idx === currentQuestionIndex;
              const isDone = Boolean(answersByQuestionId[q.id] || q.answered);
              return (
                <button
                  key={q.id || idx}
                  type="button"
                  onClick={() => selectQuestion(idx)}
                  className={`px-3 py-1 rounded-lg text-xs font-semibold transition-all ${
                    isCurrent
                      ? 'bg-indigo-600 text-white shadow'
                      : isDone
                      ? 'bg-emerald-100 text-emerald-800 hover:bg-emerald-200'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                  }`}
                >
                  Q{idx + 1} {isDone ? '✓' : ''}
                </button>
              );
            })}
          </div>
        </div>

        {error && (
          <div className="bg-red-50 border border-red-200 text-red-700 px-4 py-3 rounded-lg mb-4 text-sm">
            {error}
          </div>
        )}

        <QuestionCard
          question={currentQuestion}
          questionNumber={currentQuestionIndex + 1}
          totalQuestions={questions.length}
          aiEnabled={aiEnabled}
        />

        <div className="bg-white rounded-xl shadow-md border border-gray-100 p-6">
          <div className="flex justify-between items-center mb-3">
            <div className="flex items-center gap-3">
              <h3 className="text-lg font-semibold text-gray-800">Your Answer</h3>
              <span className="text-xs text-gray-400">{wordCount} words</span>
            </div>
            <div className="flex items-center gap-4">
              <button
                type="button"
                onClick={handleGetHint}
                disabled={loadingHint}
                className="text-indigo-600 hover:text-indigo-800 text-sm font-semibold"
              >
                {loadingHint ? 'Loading Hint...' : hintData ? 'Hide Hint' : '💡 Get Tailored Hint'}
              </button>
              <button
                type="button"
                onClick={handleGetSampleAnswer}
                disabled={loadingSample}
                className="text-purple-600 hover:text-purple-800 text-sm font-semibold"
              >
                {loadingSample ? 'Loading Answer...' : sampleAnswerData ? 'Hide Sample Answer' : '📖 Sample Ideal Answer'}
              </button>
            </div>
          </div>

          <textarea
            value={answer}
            onChange={(e) => setAnswer(e.target.value)}
            placeholder="Explain your approach, architectural tradeoffs, specific examples, and measurable results..."
            className="w-full h-44 px-4 py-3 border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500 resize-y"
          />

          {hintData && (
            <div className="mt-4 p-4 bg-amber-50 border border-amber-200 rounded-lg">
              <h4 className="font-semibold text-amber-900 mb-1.5">💡 Tailored Coaching Hint</h4>
              <p className="text-amber-800 text-sm mb-2">{hintData.hint}</p>
              {hintData.expectedPoints?.length > 0 && (
                <div className="flex flex-wrap gap-1.5">
                  {hintData.expectedPoints.map((pt, i) => (
                    <span key={i} className="text-xs bg-white text-amber-900 px-2 py-0.5 rounded border border-amber-200">
                      {pt}
                    </span>
                  ))}
                </div>
              )}
            </div>
          )}

          {sampleAnswerData && (
            <div className="mt-4 p-4 bg-purple-50 border border-purple-200 rounded-lg">
              <div className="flex items-center justify-between gap-2 mb-1.5">
                <h4 className="font-semibold text-purple-900">📖 How to Answer (Sample Ideal Answer)</h4>
                <span className="text-xs text-purple-700 font-medium">
                  {currentQuestion.category?.toLowerCase().includes('hr') ? 'STAR Method' : '4-Step Technical + Metric'}
                </span>
              </div>
              <p className="text-purple-900 text-sm leading-relaxed">{sampleAnswerData.sampleAnswer}</p>
            </div>
          )}

          {feedback && (
            <div className="mt-4 p-5 bg-gradient-to-r from-emerald-50 to-teal-50 border border-emerald-200 rounded-xl">
              <div className="flex flex-wrap items-center justify-between gap-2 mb-3">
                <h4 className="font-bold text-emerald-900">🤖 Evaluation</h4>
                <div className="flex items-center gap-3 text-xs font-semibold">
                  <span className="bg-white px-2.5 py-1 rounded-md text-emerald-800 border border-emerald-200">
                    Overall: {feedback.score}/100
                  </span>
                  {feedback.technicalScore !== undefined && (
                    <span className="bg-white px-2.5 py-1 rounded-md text-indigo-700 border border-indigo-200">
                      Tech: {feedback.technicalScore}%
                    </span>
                  )}
                  {feedback.communicationScore !== undefined && (
                    <span className="bg-white px-2.5 py-1 rounded-md text-sky-700 border border-sky-200">
                      Comm: {feedback.communicationScore}%
                    </span>
                  )}
                  {feedback.relevanceScore !== undefined && (
                    <span className="bg-white px-2.5 py-1 rounded-md text-purple-700 border border-purple-200">
                      Relevance: {feedback.relevanceScore}%
                    </span>
                  )}
                </div>
              </div>
              <p className="text-emerald-900 text-sm mb-3">{feedback.feedback}</p>
              {feedback.assessment && (
                <div className="bg-white/80 p-3 rounded-lg text-sm text-slate-700 mb-3">
                  <strong className="text-emerald-900">Detailed Assessment:</strong> {feedback.assessment}
                </div>
              )}
              <div className="flex flex-wrap gap-2">
                {feedback.matchedKeywords?.map((kw, i) => (
                  <span key={`m-${i}`} className="text-xs bg-emerald-100 text-emerald-800 px-2 py-0.5 rounded-full">
                    ✓ {kw}
                  </span>
                ))}
                {feedback.missedKeywords?.map((kw, i) => (
                  <span key={`x-${i}`} className="text-xs bg-amber-100 text-amber-800 px-2 py-0.5 rounded-full">
                    + Consider: {kw}
                  </span>
                ))}
              </div>
            </div>
          )}

          <div className="flex flex-wrap justify-between gap-3 mt-6">
            <Button
              onClick={handleNextQuestion}
              variant="secondary"
              disabled={submitting || completing}
            >
              {currentQuestionIndex < questions.length - 1 ? 'Next Question →' : 'Complete & View Report →'}
            </Button>
            <Button
              onClick={handleSubmitAnswer}
              disabled={submitting || !answer.trim()}
            >
              {submitting ? 'Evaluating...' : feedback ? 'Re-submit Answer' : 'Submit Answer'}
            </Button>
          </div>
        </div>
      </div>
    </div>
  );
};

export default Interview;
