import type { Metadata } from "next";
import { SignupForm } from "@/components/staff/SignupForm";

export const metadata: Metadata = { title: "Join your team" };

export default function SignupPage() {
  return <SignupForm />;
}
