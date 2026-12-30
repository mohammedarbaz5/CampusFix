import { Navigate } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';

export default function OAuthCallback() {
  const { user, isLoading } = useAuth();
  if (isLoading) return <p className="p-8 text-center">Checking your campus account…</p>;
  if (!user) return <Navigate to="/login?oauth=failed" replace />;
  const portal = ['ADMIN','SUPER_ADMIN'].includes(user.role) ? 'admin' : user.role === 'STUDENT' ? 'student' : 'staff';
  return <Navigate to={`/${portal}/dashboard`} replace />;
}
