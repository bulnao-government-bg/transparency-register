import "./App.css";
import { Routes, Route, Navigate } from "react-router-dom";
import Layout from "./components/Layout";
import RequireAuth from "./components/RequireAuth";
import AccessibilityWidget from "./components/AccessibilityWidget";
import PublicSearchPage from "./pages/PublicSearchPage";
import AdvancedSearchPage from "./pages/AdvancedSearchPage";
import RegistryEntryDetailPage from "./pages/RegistryEntryDetailPage";
import CalendarPage from "./pages/CalendarPage";
import PublicMeetingDetailPage from "./pages/PublicMeetingDetailPage";
import FootprintPage from "./pages/FootprintPage";
import OpenDataPage from "./pages/OpenDataPage";
import LoginPage from "./pages/LoginPage";
import EauthCallbackPage from "./pages/EauthCallbackPage";
import SignupPage from "./pages/SignupPage";
import AccountHomePage from "./pages/AccountHomePage";
import SelfRegistrationPage from "./pages/SelfRegistrationPage";
import MyRegistrationsPage from "./pages/MyRegistrationsPage";
import RegistrationDetailPage from "./pages/RegistrationDetailPage";
import ChangeParticularsPage from "./pages/ChangeParticularsPage";
import AddDraftActsPage from "./pages/AddDraftActsPage";
import MeetingsPage from "./pages/MeetingsPage";
import MeetingDetailPage from "./pages/MeetingDetailPage";
import NewMeetingPage from "./pages/NewMeetingPage";
import InstitutionUsersPage from "./pages/InstitutionUsersPage";
import InstitutionRepresentativesPage from "./pages/InstitutionRepresentativesPage";
import PartnerClientPage from "./pages/PartnerClientPage";
import DraftActsPage from "./pages/DraftActsPage";
import DraftActDetailPage from "./pages/DraftActDetailPage";
import InboxPage from "./pages/InboxPage";
import ContentPage from "./pages/ContentPage";
import NotFoundPage from "./pages/NotFoundPage";

const CONTENT_PAGE_SLUGS = [
  "accessibility-policy",
  "accessibility-statement",
  "cookies",
  "legislation",
  "reports",
  "faq",
  "guidelines",
];

export default function App() {
  return (
    <>
      <AccessibilityWidget />
      <Routes>
      <Route element={<Layout />}>
        <Route path="/" element={<PublicSearchPage />} />
        <Route path="/search" element={<AdvancedSearchPage />} />
        <Route path="/registry" element={<Navigate to="/search" replace />} />
        <Route path="/registry/:number" element={<RegistryEntryDetailPage />} />
        <Route path="/calendar" element={<CalendarPage />} />
        <Route path="/calendar/meetings/:number" element={<PublicMeetingDetailPage />} />
        <Route path="/footprint/:draftActId" element={<FootprintPage />} />
        <Route path="/open-data" element={<OpenDataPage />} />
        {CONTENT_PAGE_SLUGS.map((slug) => (
          <Route key={slug} path={`/${slug}`} element={<ContentPage slug={slug} />} />
        ))}
        <Route path="/login" element={<LoginPage />} />
        <Route path="/account/eauth-callback" element={<EauthCallbackPage />} />
        <Route path="/signup" element={<SignupPage />} />
        <Route
          path="/account"
          element={
            <RequireAuth>
              <AccountHomePage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/register"
          element={
            <RequireAuth>
              <SelfRegistrationPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/register/:id"
          element={
            <RequireAuth>
              <SelfRegistrationPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/registrations"
          element={
            <RequireAuth>
              <MyRegistrationsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/registrations/:id"
          element={
            <RequireAuth>
              <RegistrationDetailPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/registrations/:id/particulars"
          element={
            <RequireAuth>
              <ChangeParticularsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/registrations/:id/draft-acts"
          element={
            <RequireAuth>
              <AddDraftActsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/meetings"
          element={
            <RequireAuth>
              <MeetingsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/meetings/:id"
          element={
            <RequireAuth>
              <MeetingDetailPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/meetings/new"
          element={
            <RequireAuth roles={["CALENDAR_USER", "INSTITUTION_ADMIN"]}>
              <NewMeetingPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/meetings/:id/edit"
          element={
            <RequireAuth roles={["CALENDAR_USER", "INSTITUTION_ADMIN"]}>
              <NewMeetingPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/institution-representatives"
          element={
            <RequireAuth roles={["INSTITUTION_ADMIN"]}>
              <InstitutionRepresentativesPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/institution-users"
          element={
            <RequireAuth roles={["INSTITUTION_ADMIN"]}>
              <InstitutionUsersPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/partner-client"
          element={
            <RequireAuth roles={["INSTITUTION_ADMIN"]}>
              <PartnerClientPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/draft-acts"
          element={
            <RequireAuth roles={["CALENDAR_USER", "INSTITUTION_ADMIN"]}>
              <DraftActsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/draft-acts/:id"
          element={
            <RequireAuth roles={["CALENDAR_USER", "INSTITUTION_ADMIN"]}>
              <DraftActDetailPage />
            </RequireAuth>
          }
        />
        <Route
          path="/account/inbox"
          element={
            <RequireAuth roles={["INTEREST_REPRESENTATIVE", "LEGAL_REPRESENTATIVE", "AUTHORIZED_PERSON"]}>
              <InboxPage />
            </RequireAuth>
          }
        />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
      </Routes>
    </>
  );
}
