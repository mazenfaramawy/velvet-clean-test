import { GuestProfile } from "@/components/guests/GuestProfile";

export default async function GuestPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return <GuestProfile id={id} />;
}
