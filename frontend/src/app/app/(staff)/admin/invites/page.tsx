import type { Metadata } from "next";
import { InvitesAdmin } from "@/components/admin/InvitesAdmin";

export const metadata: Metadata = { title: "Invite codes" };

export default function Page() {
  return <InvitesAdmin />;
}
