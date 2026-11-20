import type { Metadata } from "next";
import { MyPass } from "@/components/events/MyPass";

export const metadata: Metadata = { title: "Your pass", robots: { index: false } };

export default async function PassPage({ params }: { params: Promise<{ token: string }> }) {
  const { token } = await params;
  return <MyPass token={token} />;
}
