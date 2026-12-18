import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { interviewAPI } from '../services/api';
import Sidebar from '../components/Sidebar';
import Card from '../components/Card';
import Button from '../components/Button';

const SAMPLE_RESUME = `Senior Full-Stack Software Engineer with 5+ years of experience building scalable web applications in Java, Spring Boot, React, and TypeScript.
- Designed REST API microservices backed by PostgreSQL and Redis caching, cutting p99 API latency by 42%.
- Built CI/CD pipelines with Docker and GitHub Actions; wrote automated JUnit and Jest test suites.
- Collaborated cross-functionally in Agile teams and mentored 3 junior engineers.`;

const SAMPLE_JD = `We are hiring a Senior Backend / Full-Stack Engineer to scale our AI-powered SaaS platform.
Requirements:
- Strong proficiency in Java, Spring Boot, React, TypeScript, and REST API design.
- Experience with Cloud Firestore or distributed NoSQL stores, Kafka event streaming, and Kubernetes deployments on AWS.
- Solid understanding of System Design, Caching, Observability, and automated testing.`;

const InterviewSetup = () => {
  const [formData, setFormData] = useState({
    targetRole: '',
    targetCompany: '',
    experienceLevel: 'Mid-Level',
    interviewType: 'Technical + HR',
    difficulty: 'Progressive',
    numberOfQuestions: 6,
    resumeText: '',
    jobDescription: '',
    resumeFileName: '',
  });
  const [analysis, setAnalysis] = useState(null);
  const [analyzing, setAnalyzing] = useState(false);
  const [parsingFile, setParsingFile] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const navigate = useNavigate();

  const handleChange = (e) => {
    const { name, value } = e.target;
    setFormData((prev) => ({
      ...prev,
      [name]: name === 'numberOfQuestions' ? Number(value) || 1 : value,
    }));
  };

  const handleResumeUpload = async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setError('');
    setParsingFile(true);
    try {
      const response = await interviewAPI.parseResume(file);
      setFormData((prev) => ({
        ...prev,
        resumeText: response.data.text || '',
        resumeFileName: response.data.fileName || file.name,
      }));
      setAnalysis(null);
    } catch (err) {
      setError(err.response?.data?.error || 'Could not parse uploaded resume file. Try pasting text directly.');
    } finally {
      setParsingFile(false);
    }
  };

  const handleLoadSample = () => {
    setFormData((prev) => ({
      ...prev,
      targetRole: prev.targetRole || 'Senior Full-Stack Engineer',
      targetCompany: prev.targetCompany || 'CloudScale AI',
      experienceLevel: 'Senior',
      resumeText: SAMPLE_RESUME,
      jobDescription: SAMPLE_JD,
      resumeFileName: 'sample-resume.txt',
    }));
    setAnalysis(null);
    setError('');
  };

  const handleAnalyzeMatch = async () => {
    if (!formData.resumeText.trim() && !formData.jobDescription.trim()) {
      setError('Paste or upload a resume and/or job description first to analyze match.');
      return;
    }
    setError('');
    setAnalyzing(true);
    try {
      const response = await interviewAPI.analyzeProfile({
        targetRole: formData.targetRole,
        targetCompany: formData.targetCompany,
        experienceLevel: formData.experienceLevel,
        resumeText: formData.resumeText,
        jobDescription: formData.jobDescription,
      });
      setAnalysis(response.data);
    } catch {
      setError('Unable to analyze resume match. Make sure the backend server is running.');
    } finally {
      setAnalyzing(false);
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);

    try {
      const payload = {
        ...formData,
        numberOfQuestions: Math.max(1, Math.min(20, Number(formData.numberOfQuestions) || 5)),
        focusAreas: analysis?.focusAreas || [],
      };
      const response = await interviewAPI.create(payload);
      navigate(`/interview/${response.data.id}`);
    } catch (err) {
      if (err.response) {
        setError(`Server error: ${err.response.data?.message || err.response.statusText}`);
      } else if (err.request) {
        setError('Cannot connect to server. Please make sure the backend is running.');
      } else {
        setError('Failed to create interview. Please try again.');
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="flex">
      <Sidebar />
      <div className="md:ml-64 flex-1 p-6 md:p-8 max-w-6xl">
        <div className="flex flex-wrap items-center justify-between gap-4 mb-6 animate-fade-in">
          <div className="flex items-center space-x-3">
            <h1 className="text-3xl font-bold bg-gradient-to-r from-indigo-600 to-purple-600 bg-clip-text text-transparent">
              Interview Studio
            </h1>
            <div className="flex items-center space-x-2 bg-gradient-to-r from-purple-500 to-indigo-500 text-white px-3 py-1 rounded-full text-xs font-semibold">
              <span>✨</span>
              <span>Resume + JD Tailored</span>
            </div>
          </div>
          <Button type="button" variant="secondary" onClick={handleLoadSample} className="text-sm py-2 px-4">
            📄 Load Sample Resume & JD
          </Button>
        </div>

        {error && (
          <div className="bg-red-50 border border-red-300 text-red-700 px-4 py-3 rounded-lg mb-6 text-sm">
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="grid grid-cols-1 lg:grid-cols-12 gap-6">
          {/* Left column: Role & Session Config */}
          <Card className="lg:col-span-5 h-fit" title="1. Role & Session Settings">
            <div className="space-y-4">
              <div>
                <label className="block text-gray-700 text-sm font-bold mb-1.5">Target Role *</label>
                <input
                  type="text"
                  name="targetRole"
                  value={formData.targetRole}
                  onChange={handleChange}
                  placeholder="e.g., Java Backend Developer, React Engineer"
                  className="w-full px-3 py-2.5 border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  required
                />
              </div>

              <div>
                <label className="block text-gray-700 text-sm font-bold mb-1.5">
                  Target Company <span className="font-normal text-gray-400">(optional)</span>
                </label>
                <input
                  type="text"
                  name="targetCompany"
                  value={formData.targetCompany}
                  onChange={handleChange}
                  placeholder="e.g., Stripe, Google, Startup"
                  className="w-full px-3 py-2.5 border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-gray-700 text-sm font-bold mb-1.5">Level</label>
                  <select
                    name="experienceLevel"
                    value={formData.experienceLevel}
                    onChange={handleChange}
                    className="w-full px-3 py-2.5 border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  >
                    <option value="Junior">Junior</option>
                    <option value="Mid-Level">Mid-Level</option>
                    <option value="Senior">Senior</option>
                    <option value="Staff / Lead">Staff / Lead</option>
                  </select>
                </div>
                <div>
                  <label className="block text-gray-700 text-sm font-bold mb-1.5">Interview Type</label>
                  <select
                    name="interviewType"
                    value={formData.interviewType}
                    onChange={handleChange}
                    className="w-full px-3 py-2.5 border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  >
                    <option value="Technical + HR">Technical + HR (Recommended)</option>
                    <option value="Mixed">Mixed (Tech + System Design + HR)</option>
                    <option value="Technical">Technical Only</option>
                    <option value="System Design">System Design</option>
                    <option value="Behavioral / HR">HR / Behavioral Only</option>
                  </select>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-gray-700 text-sm font-bold mb-1.5">Difficulty</label>
                  <select
                    name="difficulty"
                    value={formData.difficulty}
                    onChange={handleChange}
                    className="w-full px-3 py-2.5 border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  >
                    <option value="Progressive">Progressive (Easy → Medium → Hard)</option>
                    <option value="Easy">Easy</option>
                    <option value="Medium">Medium</option>
                    <option value="Hard">Hard</option>
                  </select>
                </div>
                <div>
                  <label className="block text-gray-700 text-sm font-bold mb-1.5">Questions (1–20)</label>
                  <input
                    type="number"
                    name="numberOfQuestions"
                    value={formData.numberOfQuestions}
                    onChange={handleChange}
                    min="1"
                    max="20"
                    className="w-full px-3 py-2.5 border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500"
                    required
                  />
                </div>
              </div>

              <Button type="submit" disabled={loading} className="w-full mt-2">
                {loading ? 'Generating Tailored Interview...' : '🚀 Start Tailored Interview'}
              </Button>
            </div>
          </Card>

          {/* Right column: Resume + Job Description Tailoring */}
          <div className="lg:col-span-7 space-y-6">
            <Card title="2. Resume & Job Description Tailoring">
              <div className="space-y-4">
                <div>
                  <div className="flex flex-wrap items-center justify-between gap-2 mb-1.5">
                    <label className="text-gray-700 text-sm font-bold">
                      Your Resume <span className="font-normal text-gray-400">(PDF, TXT, MD, or paste)</span>
                    </label>
                    <label className="cursor-pointer text-xs font-semibold text-indigo-600 hover:text-indigo-800 bg-indigo-50 px-3 py-1.5 rounded-lg border border-indigo-200">
                      {parsingFile ? 'Reading file...' : '📎 Upload Resume'}
                      <input
                        type="file"
                        accept=".pdf,.txt,.md"
                        onChange={handleResumeUpload}
                        className="hidden"
                      />
                    </label>
                  </div>
                  {formData.resumeFileName && (
                    <p className="text-xs text-emerald-700 mb-1.5">Loaded: {formData.resumeFileName}</p>
                  )}
                  <textarea
                    name="resumeText"
                    value={formData.resumeText}
                    onChange={handleChange}
                    rows={5}
                    placeholder="Paste your resume highlights, projects, and tech stack..."
                    className="w-full px-3 py-2.5 border border-gray-300 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  />
                </div>

                <div>
                  <label className="block text-gray-700 text-sm font-bold mb-1.5">
                    Target Job Description <span className="font-normal text-gray-400">(optional, boosts skill-gap targeting)</span>
                  </label>
                  <textarea
                    name="jobDescription"
                    value={formData.jobDescription}
                    onChange={handleChange}
                    rows={4}
                    placeholder="Paste the job description requirements to surface skill-gap questions..."
                    className="w-full px-3 py-2.5 border border-gray-300 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  />
                </div>

                <div className="flex items-center justify-between pt-1">
                  <p className="text-xs text-gray-500">
                    Questions will probe both your matched projects and missing JD skills.
                  </p>
                  <Button
                    type="button"
                    variant="secondary"
                    onClick={handleAnalyzeMatch}
                    disabled={analyzing}
                    className="text-sm py-2 px-4"
                  >
                    {analyzing ? 'Analyzing...' : '🔍 Analyze Match'}
                  </Button>
                </div>
              </div>
            </Card>

            {analysis && (
              <Card title="Resume–JD Fit Preview" className="border-indigo-200 bg-gradient-to-br from-white to-indigo-50/40">
                <div className="flex items-center justify-between mb-4">
                  <div>
                    <p className="text-sm text-gray-600">Estimated Profile Match</p>
                    <p className="text-3xl font-bold text-indigo-700">{analysis.matchScore}%</p>
                  </div>
                  <div className="w-1/2 bg-gray-200 h-3 rounded-full overflow-hidden">
                    <div
                      className="h-3 bg-gradient-to-r from-indigo-500 to-purple-500 rounded-full transition-all duration-500"
                      style={{ width: `${analysis.matchScore}%` }}
                    />
                  </div>
                </div>

                <div className="grid grid-cols-1 md:grid-cols-2 gap-4 mb-4">
                  <div>
                    <h4 className="text-xs font-bold uppercase tracking-wider text-emerald-700 mb-2">
                      Matched Skills ({analysis.matchedSkills?.length || 0})
                    </h4>
                    <div className="flex flex-wrap gap-1.5">
                      {(analysis.matchedSkills?.length ? analysis.matchedSkills : ['None detected yet']).map((skill, idx) => (
                        <span key={idx} className="text-xs bg-emerald-100 text-emerald-800 px-2.5 py-1 rounded-full font-medium">
                          ✓ {skill}
                        </span>
                      ))}
                    </div>
                  </div>
                  <div>
                    <h4 className="text-xs font-bold uppercase tracking-wider text-amber-700 mb-2">
                      Skill Gaps to Practice ({analysis.gapSkills?.length || 0})
                    </h4>
                    <div className="flex flex-wrap gap-1.5">
                      {(analysis.gapSkills?.length ? analysis.gapSkills : ['No major gaps detected']).map((skill, idx) => (
                        <span key={idx} className="text-xs bg-amber-100 text-amber-800 px-2.5 py-1 rounded-full font-medium">
                          ⚡ {skill}
                        </span>
                      ))}
                    </div>
                  </div>
                </div>

                {analysis.focusAreas?.length > 0 && (
                  <div className="pt-3 border-t border-indigo-100">
                    <h4 className="text-xs font-bold uppercase tracking-wider text-indigo-700 mb-1.5">
                      Planned Interview Focus
                    </h4>
                    <ul className="text-sm text-gray-700 space-y-1">
                      {analysis.focusAreas.map((area, i) => (
                        <li key={i}>• {area}</li>
                      ))}
                    </ul>
                  </div>
                )}
              </Card>
            )}
          </div>
        </form>
      </div>
    </div>
  );
};

export default InterviewSetup;
