import { lazy, Suspense } from 'react';
import { BrowserRouter, Route, Routes } from 'react-router-dom';
import { MotionConfig } from 'motion/react';
import { AuthProvider } from './context/AuthContext';
import { ThemeProvider } from './context/ThemeContext';
import { AiSessionProvider } from './context/AiSessionContext';
import ProtectedRoute from './components/auth/ProtectedRoute';
import MainLayout from './layouts/MainLayout';

const LandingPage = lazy(() => import('./pages/LandingPage'));
const SampleWorkspacePage = lazy(() => import('./pages/SampleWorkspacePage'));
const DocumentationPage = lazy(() => import('./pages/DocumentationPage'));
const SignInPage = lazy(() => import('./pages/SignInPage'));
const RegisterPage = lazy(() => import('./pages/RegisterPage'));
const ForgotPasswordPage = lazy(() => import('./pages/ForgotPasswordPage'));
const ProfilePage = lazy(() => import('./pages/ProfilePage'));
const DashboardPage = lazy(() => import('./pages/DashboardPage'));
const RepositoryDetailPage = lazy(() => import('./pages/RepositoryDetailPage'));
const AiSettingsPage = lazy(() => import('./pages/AiSettingsPage'));
const AiChatPage = lazy(() => import('./pages/AiChatPage'));
const NotFoundPage = lazy(() => import('./pages/NotFoundPage'));

function RouteLoadingFallback() {
  return (
    <div className="flex min-h-[60vh] items-center justify-center">
      <div className="h-6 w-6 animate-spin rounded-full border-2 border-slate-700 border-t-cyan-400" />
    </div>
  );
}

export default function App() {
  return (
    <ThemeProvider>
      <MotionConfig reducedMotion="user">
        <AuthProvider>
      <AiSessionProvider>
        <BrowserRouter>
          <Suspense fallback={<RouteLoadingFallback />}>
            <Routes>
            <Route element={<MainLayout />}>
              <Route path="/" element={<LandingPage />} />
              <Route path="/docs" element={<DocumentationPage />} />
              <Route path="/sign-in" element={<SignInPage />} />
              <Route path="/register" element={<RegisterPage />} />
              <Route path="/forgot-password" element={<ForgotPasswordPage />} />
              <Route
                path="/dashboard"
                element={
                  <ProtectedRoute>
                    <DashboardPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/settings/ai"
                element={
                  <ProtectedRoute>
                    <AiSettingsPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/profile"
                element={
                  <ProtectedRoute>
                    <ProfilePage />
                  </ProtectedRoute>
                }
              />
              <Route path="*" element={<NotFoundPage />} />
            </Route>

            <Route element={<MainLayout hideFooter />}>
              <Route path="/workspace/sample" element={<SampleWorkspacePage />} />
              <Route
                path="/ai/chat"
                element={
                  <ProtectedRoute>
                    <AiChatPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/repositories/:id"
                element={
                  <ProtectedRoute>
                    <RepositoryDetailPage />
                  </ProtectedRoute>
                }
              />
            </Route>
            </Routes>
          </Suspense>
        </BrowserRouter>
      </AiSessionProvider>
    </AuthProvider>
    </MotionConfig>
    </ThemeProvider>
  );
}
