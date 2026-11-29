import type { ReactNode } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './auth/AuthContext';
import { AppShell } from './layout/AppShell';
import { LoginPage } from './pages/LoginPage';
import { DashboardRouter } from './pages/dashboards/DashboardRouter';
import { IncidentsPage } from './pages/incidents/IncidentsPage';
import { IncidentDetailPage } from './pages/incidents/IncidentDetailPage';
import { CatalogPage } from './pages/catalog/CatalogPage';
import { MajorIncidentsPage } from './pages/major-incidents/MajorIncidentsPage';
import { MajorIncidentDetailPage } from './pages/major-incidents/MajorIncidentDetailPage';
import { ProblemsPage } from './pages/problems/ProblemsPage';
import { ProblemDetailPage } from './pages/problems/ProblemDetailPage';
import { ServiceNowPage } from './pages/servicenow/ServiceNowPage';
import { AuditTrailsPage } from './pages/admin/AuditTrailsPage';
import { UsersGroupsPage } from './pages/admin/UsersGroupsPage';

function ProtectedShell({
  requiredRoles,
  requireAdmin = false,
  children,
}: {
  requiredRoles?: string[];
  requireAdmin?: boolean;
  children: ReactNode;
}) {
  const { isAuthenticated, isAdmin, hasRole } = useAuth();
  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }
  if (requireAdmin && !isAdmin) {
    return <Navigate to="/dashboard" replace />;
  }
  if (requiredRoles && !requiredRoles.some((r) => hasRole(r))) {
    return <Navigate to="/dashboard" replace />;
  }
  return <AppShell>{children}</AppShell>;
}

function AppRoutes() {
  const { isAuthenticated } = useAuth();

  return (
    <Routes>
      <Route
        path="/login"
        element={isAuthenticated ? <Navigate to="/dashboard" replace /> : <LoginPage />}
      />

      <Route
        path="/dashboard"
        element={
          <ProtectedShell>
            <DashboardRouter />
          </ProtectedShell>
        }
      />

      <Route
        path="/catalog"
        element={
          <ProtectedShell requiredRoles={['catalog', 'itil']}>
            <CatalogPage />
          </ProtectedShell>
        }
      />

      <Route
        path="/incidents"
        element={
          <ProtectedShell requiredRoles={['itil', 'sn_incident_read']}>
            <IncidentsPage />
          </ProtectedShell>
        }
      />
      <Route
        path="/incidents/:id"
        element={
          <ProtectedShell requiredRoles={['itil', 'sn_incident_read']}>
            <IncidentDetailPage />
          </ProtectedShell>
        }
      />

      <Route
        path="/major-incidents"
        element={
          <ProtectedShell requiredRoles={['major_incident_manager']}>
            <MajorIncidentsPage />
          </ProtectedShell>
        }
      />
      <Route
        path="/major-incidents/:id"
        element={
          <ProtectedShell requiredRoles={['major_incident_manager']}>
            <MajorIncidentDetailPage />
          </ProtectedShell>
        }
      />

      <Route
        path="/problems"
        element={
          <ProtectedShell requiredRoles={['problem_manager', 'itil']}>
            <ProblemsPage />
          </ProtectedShell>
        }
      />
      <Route
        path="/problems/:id"
        element={
          <ProtectedShell requiredRoles={['problem_manager', 'itil']}>
            <ProblemDetailPage />
          </ProtectedShell>
        }
      />

      <Route
        path="/servicenow"
        element={
          <ProtectedShell requiredRoles={['itil']}>
            <ServiceNowPage />
          </ProtectedShell>
        }
      />

      <Route
        path="/admin/users-groups"
        element={
          <ProtectedShell requireAdmin>
            <UsersGroupsPage />
          </ProtectedShell>
        }
      />
      <Route
        path="/admin/audit"
        element={
          <ProtectedShell requireAdmin>
            <AuditTrailsPage />
          </ProtectedShell>
        }
      />

      <Route path="*" element={<Navigate to={isAuthenticated ? '/dashboard' : '/login'} replace />} />
    </Routes>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <AppRoutes />
    </AuthProvider>
  );
}
