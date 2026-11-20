import type { Metadata } from "next";
import { PublicEventPage } from "@/components/events/PublicEventPage";

export const metadata: Metadata = { title: "Event" };

export default async function EventPage({ params }: { params: Promise<{ slug: string }> }) {
  const { slug } = await params;
  return <PublicEventPage slug={slug} />;
}
