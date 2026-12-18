const SOURCE_BADGES = {
  'Resume Deep-Dive': 'bg-emerald-100 text-emerald-800',
  'JD Skill Gap': 'bg-amber-100 text-amber-800',
  Behavioral: 'bg-sky-100 text-sky-800',
  'HR / Behavioral': 'bg-sky-100 text-sky-800',
  'Core Role': 'bg-indigo-100 text-indigo-800',
};

const DIFFICULTY_BADGES = {
  Easy: 'bg-emerald-100 text-emerald-800',
  Medium: 'bg-amber-100 text-amber-800',
  Hard: 'bg-rose-100 text-rose-800',
};

const QuestionCard = ({ question, questionNumber, totalQuestions, aiEnabled }) => {
  const sourceStyle = SOURCE_BADGES[question.focusSource] || SOURCE_BADGES['Core Role'];
  const difficultyStyle = DIFFICULTY_BADGES[question.difficulty] || 'bg-indigo-100 text-indigo-800';

  return (
    <div className="bg-white rounded-xl shadow-lg p-6 mb-6 transition-all duration-300 border border-gray-100 animate-fade-in">
      <div className="flex flex-wrap justify-between items-center gap-2 mb-4">
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-sm text-gray-500 font-semibold">
            Question {questionNumber} of {totalQuestions}
          </span>
          {question.focusSource && (
            <span className={`text-xs px-2.5 py-1 rounded-full font-semibold ${sourceStyle}`}>
              {question.focusSource}
            </span>
          )}
          {aiEnabled && (
            <span className="bg-gradient-to-r from-purple-100 to-indigo-100 text-purple-800 text-xs px-2.5 py-1 rounded-full font-medium">
              ✨ AI Generated
            </span>
          )}
        </div>
        <div className="flex items-center gap-2">
          {question.category && (
            <span className="bg-gray-100 text-gray-700 text-xs px-3 py-1 rounded-full font-medium">
              {question.category}
            </span>
          )}
          <span className={`text-xs px-3 py-1 rounded-full font-semibold ${difficultyStyle}`}>
            {question.difficulty}
          </span>
        </div>
      </div>

      <h3 className="text-xl font-semibold text-gray-800 mb-4 leading-relaxed">
        {question.questionText}
      </h3>

      {question.targetSkills?.length > 0 && (
        <div className="flex flex-wrap items-center gap-2 pt-3 border-t border-gray-100">
          <span className="text-xs text-gray-500 font-medium">Evaluated skills:</span>
          {question.targetSkills.map((skill, idx) => (
            <span key={idx} className="bg-slate-100 text-slate-700 text-xs px-2.5 py-1 rounded-md font-medium">
              {skill}
            </span>
          ))}
        </div>
      )}
    </div>
  );
};

export default QuestionCard;
