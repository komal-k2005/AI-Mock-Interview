import { useState, useEffect } from 'react';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import { logout } from '../services/firebase';

const Navbar = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const [isLoggedIn, setIsLoggedIn] = useState(Boolean(localStorage.getItem('token')));

  useEffect(() => {
    const syncAuth = () => setIsLoggedIn(Boolean(localStorage.getItem('token')));
    syncAuth();
    window.addEventListener('auth-change', syncAuth);
    window.addEventListener('storage', syncAuth);
    return () => {
      window.removeEventListener('auth-change', syncAuth);
      window.removeEventListener('storage', syncAuth);
    };
  }, [location.pathname]);

  const handleLogout = async () => {
    await logout();
    localStorage.removeItem('token');
    localStorage.removeItem('user');
    window.dispatchEvent(new Event('auth-change'));
    navigate('/login');
  };

  return (
    <nav className="bg-white border-b border-slate-200 shadow-sm print:hidden">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex items-center justify-between h-16">
          <div className="flex items-center space-x-3">
            <Link
              to={isLoggedIn ? '/dashboard' : '/'}
              className="text-xl sm:text-2xl font-bold flex items-center space-x-2 text-slate-800 hover:text-indigo-600 transition-colors"
            >
              <span>🤖</span>
              <span>AI Mock Interview</span>
            </Link>
            <div className="hidden sm:flex items-center space-x-2 bg-indigo-50 px-2.5 py-1 rounded-full text-xs text-indigo-700 font-medium">
              <span className="w-2 h-2 bg-indigo-500 rounded-full animate-pulse"></span>
              <span>Resume + JD Tailored</span>
            </div>
          </div>
          <div className="flex items-center space-x-3 sm:space-x-4">
            {isLoggedIn ? (
              <>
                <Link
                  to="/dashboard"
                  className="text-slate-600 hover:text-indigo-600 transition-colors flex items-center space-x-1 font-medium text-sm sm:text-base"
                >
                  <span>📊</span>
                  <span>Dashboard</span>
                </Link>
                <Link
                  to="/interview-setup"
                  className="text-slate-600 hover:text-indigo-600 transition-colors flex items-center space-x-1 font-medium text-sm sm:text-base"
                >
                  <span>🎯</span>
                  <span className="hidden sm:inline">New Interview</span>
                </Link>
                <Link
                  to="/profile"
                  className="text-slate-600 hover:text-indigo-600 transition-colors flex items-center space-x-1 font-medium text-sm sm:text-base"
                >
                  <span>👤</span>
                  <span className="hidden sm:inline">Profile</span>
                </Link>
                <button
                  onClick={handleLogout}
                  className="text-slate-600 hover:text-red-600 transition-colors px-3 py-1.5 rounded-lg hover:bg-red-50 font-medium text-sm sm:text-base"
                >
                  Logout
                </button>
              </>
            ) : (
              <>
                <button
                  onClick={() => navigate('/login')}
                  className="text-slate-600 hover:text-indigo-600 transition-colors px-4 py-2 rounded-lg hover:bg-slate-50 font-medium"
                >
                  Login
                </button>
                <button
                  onClick={() => navigate('/register')}
                  className="bg-indigo-600 text-white hover:bg-indigo-700 px-5 py-2 rounded-lg transition-colors font-semibold shadow-sm hover:shadow"
                >
                  Register
                </button>
              </>
            )}
          </div>
        </div>
      </div>
    </nav>
  );
};

export default Navbar;
