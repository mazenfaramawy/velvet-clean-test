import type { Metadata } from "next";
import { MessagesAdmin } from "@/components/admin/MessagesAdmin";

export const metadata: Metadata = { title: "Messages" };

export default function Page() {
  return <MessagesAdmin />;
}
