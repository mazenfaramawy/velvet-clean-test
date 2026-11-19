import type { Metadata } from "next";
import { DoorView } from "@/components/events/DoorView";

export const metadata: Metadata = { title: "Door" };

export default function DoorPage() {
  return <DoorView />;
}
