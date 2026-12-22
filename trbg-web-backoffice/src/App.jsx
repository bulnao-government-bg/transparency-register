import "./App.css";
import { Routes, Route } from "react-router-dom";
import Layout from "./components/Layout";
import RequireAuth from "./components/RequireAuth";
import LoginPage from "./pages/LoginPage";
import DashboardPage from "./pages/DashboardPage";
import ReviewQueuePage from "./pages/ReviewQueuePage";
import RegistryRecordDetailPage from "./pages/RegistryRecordDetailPage";
import ReportingPage from "./pages/ReportingPage";
import NotificationTemplatesPage from "./pages/NotificationTemplatesPage";
import NotificationsPage from "./pages/NotificationsPage";
import OutgoingEmailsPage from "./pages/OutgoingEmailsPage";
import UserManagementPage from "./pages/UserManagementPage";
import NomenclaturesPage from "./pages/NomenclaturesPage";
import ContentPagesPage from "./pages/ContentPagesPage";
import JournalPage from "./pages/JournalPage";
import DraftActLinksPage from "./pages/DraftActLinksPage";
import PartnerClientsPage from "./pages/PartnerClientsPage";
import ReconciliationPage from "./pages/ReconciliationPage";
import ReconciliationRunPage from "./pages/ReconciliationRunPage";

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route
        element={
          <RequireAuth>
            <Layout />
          </RequireAuth>
        }
      >
        <Route path="/" element={<DashboardPage />} />
        <Route path="/review-queue" element={<ReviewQueuePage />} />
        <Route path="/notifications" element={<NotificationsPage />} />
        <Route path="/registry-records/:id" element={<RegistryRecordDetailPage />} />
        <Route path="/reporting" element={<ReportingPage />} />
        <Route
          path="/notification-templates"
          element={
            <RequireAuth roles={["ADMINISTRATOR"]}>
              <NotificationTemplatesPage />
            </RequireAuth>
          }
        />
        <Route
          path="/outgoing-emails"
          element={
            <RequireAuth roles={["ADMINISTRATOR"]}>
              <OutgoingEmailsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/users"
          element={
            <RequireAuth roles={["ADMINISTRATOR"]}>
              <UserManagementPage />
            </RequireAuth>
          }
        />
        <Route
          path="/nomenclatures"
          element={
            <RequireAuth roles={["ADMINISTRATOR"]}>
              <NomenclaturesPage />
            </RequireAuth>
          }
        />
        <Route
          path="/content-pages"
          element={
            <RequireAuth roles={["ADMINISTRATOR"]}>
              <ContentPagesPage />
            </RequireAuth>
          }
        />
        <Route
          path="/journal"
          element={
            <RequireAuth roles={["ADMINISTRATOR"]}>
              <JournalPage />
            </RequireAuth>
          }
        />
        <Route
          path="/reconciliation"
          element={
            <RequireAuth roles={["ADMINISTRATOR"]}>
              <ReconciliationPage />
            </RequireAuth>
          }
        />
        <Route
          path="/reconciliation/:id"
          element={
            <RequireAuth roles={["ADMINISTRATOR"]}>
              <ReconciliationRunPage />
            </RequireAuth>
          }
        />
        <Route
          path="/partner-clients"
          element={
            <RequireAuth roles={["ADMINISTRATOR"]}>
              <PartnerClientsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/draft-act-links"
          element={
            <RequireAuth roles={["ADMINISTRATOR"]}>
              <DraftActLinksPage />
            </RequireAuth>
          }
        />
      </Route>
    </Routes>
  );
}

