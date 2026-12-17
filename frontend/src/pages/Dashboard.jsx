import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { dashboardAPI, interviewAPI } from '../services/api';
import Sidebar from '../components/Sidebar';
import Card from '../components/Card';
import Button from '../components/Button';

const Dashboard = () => {
  const [dashboardData, setDashboardData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const navigate = useNavigate();

  const reloadDashboard = async () => {
    try {
      const response = await dashboardAPI.getData();
      setDashboardData(response.data);
      setError('');
    } catch (err) {
      console.error('Error fetching dashboard data:', err);
      setError('Could not load dashboard metrics. Ensure the backend is running.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let active = true;
    const load = async () => {
      try {
        const response = await dashboardAPI.getData();
        if (active) {
          setDashboardData(response.data);
          setError('');
        }
      } catch (err) {
        console.error('Error fetching dashboard data:', err);
        if (active) {
          setError('Could not load dashboard metrics. Ensure the backend is running.');
        }
      } finally {
        if (active) {
          setLoading(false);
        }
      }
    };
    load();
    return () => {
      active = false;
    };
  }, []);

  const handleDeleteInterview = async (id) => {
    try {
      await interviewAPI.delete(id);
      await reloadDashboard();
    } catch {
      setError('Failed to delete interview.');
    }
  };

  if (loading) {
    return (
      <div className="flex items-center justify-center min-h-screen">
        <div className="text-xl text-gray-600">Loading analytics...</div>
      </div>
    );
  }

  const recent = dashboardData?.recentInterviews || [];
  const scoreTrend = dashboardData?.scoreTrend || [];

  return (
    <div className="flex">
      <Sidebar />
      <div className="md:ml-64 flex-1 p-6 md:p-8 max-w-6xl">
        <div className="flex flex-wrap items-center justify-between gap-4 mb-6 animate-fade-in">
          <div className="flex items-center space-x-3">
            <h1 className="text-3xl font-bold bg-gradient-to-r from-indigo-600 to-purple-600 bg-clip-text text-transparent">
              Performance Dashboard
            </h1>
            <span className="bg-indigo-100 text-indigo-800 px-3 py-1 rounded-full text-xs font-semibold">
              {dashboardData?.persistenceMode === 'firestore' ? '☁️ Cloud Firestore' : '💾 Local Store'}
            </span>
            {dashboardData?.aiEnabled && (
              <span className="bg-gradient-to-r from-purple-500 to-indigo-500 text-white px-3 py-1 rounded-full text-xs font-semibold">
                ✨ AI Live
              </span>
            )}
          </div>
          <Button onClick={() => navigate('/interview-setup')} className="py-2.5 px-5 text-sm">
            🚀 New Tailored Interview
          </Button>
        </div>

        {error && (
          <div className="bg-red-50 border border-red-200 text-red-700 px-4 py-3 rounded-lg mb-6 text-sm">
            {error}
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5 mb-8">
          <Card>
            <p className="text-gray-500 text-sm font-medium mb-1">Total Interviews</p>
            <div className="text-4xl font-bold text-indigo-600">{dashboardData?.totalInterviews || 0}</div>
            <p className="text-xs text-gray-400 mt-1">
              {dashboardData?.resumeTailoredCount || 0} resume-tailored
            </p>
          </Card>
          <Card>
            <p className="text-gray-500 text-sm font-medium mb-1">Completed</p>
            <div className="text-4xl font-bold text-emerald-600">{dashboardData?.completedInterviews || 0}</div>
            <p className="text-xs text-gray-400 mt-1">
              {dashboardData?.inProgressInterviews || 0} in progress
            </p>
          </Card>
          <Card>
            <p className="text-gray-500 text-sm font-medium mb-1">Average Score</p>
            <div className="text-4xl font-bold text-blue-600">{dashboardData?.averageScore || 0}%</div>
            <p className="text-xs text-gray-400 mt-1">Across answered sessions</p>
          </Card>
          <Card>
            <p className="text-gray-500 text-sm font-medium mb-1">Personal Best</p>
            <div className="text-4xl font-bold text-purple-600">{dashboardData?.bestScore || 0}%</div>
            <p className="text-xs text-gray-400 mt-1">Highest interview score</p>
          </Card>
        </div>

        {(scoreTrend.length > 0 || dashboardData?.topMatchedSkills?.length > 0 || dashboardData?.topGapSkills?.length > 0) && (
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 mb-8">
            <Card title="Score Trend">
              {scoreTrend.length === 0 ? (
                <p className="text-sm text-gray-500">Complete an interview to see your score progression.</p>
              ) : (
                <div className="space-y-3">
                  {scoreTrend.map((pt, idx) => (
                    <div key={pt.id || idx}>
                      <div className="flex justify-between text-xs font-medium text-gray-600 mb-1">
                        <span className="truncate max-w-[70%]">{pt.label}</span>
                        <span className="font-bold text-indigo-700">{pt.score}%</span>
                      </div>
                      <div className="w-full bg-gray-100 h-2.5 rounded-full overflow-hidden">
                        <div
                          className="h-2.5 rounded-full bg-gradient-to-r from-indigo-500 to-purple-500"
                          style={{ width: `${pt.score}%` }}
                        />
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </Card>

            <Card title="Skill Profile Insights">
              <div className="space-y-4">
                <div>
                  <h4 className="text-xs font-bold uppercase text-emerald-700 mb-2">Top Verified Strengths</h4>
                  <div className="flex flex-wrap gap-1.5">
                    {(dashboardData?.topMatchedSkills?.length
                      ? dashboardData.topMatchedSkills
                      : ['Upload a resume in Interview Studio to track strengths']
                    ).map((s, i) => (
                      <span key={i} className="text-xs bg-emerald-100 text-emerald-800 px-2.5 py-1 rounded-full font-medium">
                        {s}
                      </span>
                    ))}
                  </div>
                </div>
                <div>
                  <h4 className="text-xs font-bold uppercase text-amber-700 mb-2">Frequent JD Skill Gaps</h4>
                  <div className="flex flex-wrap gap-1.5">
                    {(dashboardData?.topGapSkills?.length
                      ? dashboardData.topGapSkills
                      : ['Paste a JD in Interview Studio to detect skill gaps']
                    ).map((s, i) => (
                      <span key={i} className="text-xs bg-amber-100 text-amber-800 px-2.5 py-1 rounded-full font-medium">
                        {s}
                      </span>
                    ))}
                  </div>
                </div>
              </div>
            </Card>
          </div>
        )}

        <Card title="Your Interview History">
          {recent.length === 0 ? (
            <div className="text-center py-10">
              <div className="text-5xl mb-3">🎯</div>
              <h3 className="text-lg font-semibold text-gray-800 mb-1">No interviews yet</h3>
              <p className="text-sm text-gray-500 mb-5">
                Upload your resume and target job description to generate your first tailored mock interview.
              </p>
              <Button onClick={() => navigate('/interview-setup')}>Create Your First Interview</Button>
            </div>
          ) : (
            <div className="space-y-3">
              {recent.map((interview) => (
                <div
                  key={interview.id}
                  className="flex flex-wrap items-center justify-between gap-4 p-4 bg-slate-50 rounded-xl hover:bg-indigo-50/50 transition-all border border-slate-200"
                >
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <h4 className="font-semibold text-gray-800">{interview.role}</h4>
                      {interview.company && (
                        <span className="text-xs text-gray-500">@ {interview.company}</span>
                      )}
                      {interview.tailoredWithResume && (
                        <span className="text-xs bg-purple-100 text-purple-800 px-2 py-0.5 rounded-full font-medium">
                          Resume Fit {interview.resumeMatchScore}%
                        </span>
                      )}
                      <span
                        className={`text-xs px-2 py-0.5 rounded-full font-medium ${
                          interview.status === 'COMPLETED'
                            ? 'bg-emerald-100 text-emerald-800'
                            : 'bg-amber-100 text-amber-800'
                        }`}
                      >
                        {interview.status === 'COMPLETED' ? 'Completed' : 'In Progress'}
                      </span>
                    </div>
                    <p className="text-xs text-gray-500 mt-1">
                      {interview.date || 'Today'} • {interview.interviewType} • {interview.difficulty}
                    </p>
                  </div>
                  <div className="flex items-center gap-3">
                    <div className="text-right mr-2">
                      <span className="text-2xl font-bold text-indigo-700">{interview.score}%</span>
                      <p className="text-xs text-gray-400">Score</p>
                    </div>
                    {interview.status !== 'COMPLETED' && (
                      <Button
                        onClick={() => navigate(`/interview/${interview.id}`)}
                        className="py-1.5 px-3 text-xs"
                      >
                        Resume
                      </Button>
                    )}
                    <Button
                      onClick={() => navigate(`/result/${interview.id}`)}
                      variant="secondary"
                      className="py-1.5 px-3 text-xs"
                    >
                      Report
                    </Button>
                    <button
                      type="button"
                      onClick={() => handleDeleteInterview(interview.id)}
                      className="text-xs text-gray-400 hover:text-red-600 px-2 py-1"
                      title="Delete interview"
                    >
                      🗑
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </Card>
      </div>
    </div>
  );
};

export default Dashboard;
