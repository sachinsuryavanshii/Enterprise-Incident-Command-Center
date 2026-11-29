import { useAuth } from '../../auth/AuthContext';
import { AdminDashboard } from './AdminDashboard';
import { EngineerDashboard } from './EngineerDashboard';
import { EmployeeDashboard } from './EmployeeDashboard';

export function DashboardRouter() {
  const { isAdmin, isEngineer } = useAuth();
  if (isAdmin) return <AdminDashboard />;
  if (isEngineer) return <EngineerDashboard />;
  return <EmployeeDashboard />;
}
