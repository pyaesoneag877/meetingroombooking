import { DoorOpen, MapPin, Users } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import type { RoomSummary } from '@/api/types/room';
import { GlassCard } from '@/components/ui/GlassCard';
import { equipmentInfo } from './equipment-icons';

const MAX_ICONS = 5;

export function RoomCard({ room }: { room: RoomSummary }) {
  const [imageFailed, setImageFailed] = useState(false);
  const showImage = Boolean(room.primaryImageUrl) && !imageFailed;
  const visible = room.equipmentIcons.slice(0, MAX_ICONS);
  const hidden = room.equipmentIcons.length - visible.length;
  const where = [room.branchName, room.location].filter(Boolean).join(' · ');

  return (
    <Link to={`/rooms/${room.id}`} className="group block h-full rounded-2xl">
      <GlassCard className="flex h-full flex-col overflow-hidden p-0 transition duration-200 group-hover:-translate-y-0.5 group-hover:shadow-lg">
        <div className="relative aspect-[16/10] bg-gradient-to-br from-accent/40 to-cream/30 dark:to-cocoa/40">
          {showImage ? (
            <img
              src={room.primaryImageUrl ?? undefined}
              alt={room.roomName}
              loading="lazy"
              onError={() => setImageFailed(true)}
              className="size-full object-cover"
            />
          ) : (
            <div className="grid size-full place-items-center text-ink/50">
              <DoorOpen className="size-10" aria-hidden="true" />
            </div>
          )}
          {room.status === 'INACTIVE' && (
            <span className="absolute top-3 left-3 rounded-full bg-black/60 px-2.5 py-1 text-xs font-medium text-white">
              Inactive
            </span>
          )}
        </div>

        <div className="flex flex-1 flex-col gap-3 p-4">
          <div className="min-w-0">
            <h3 className="truncate text-lg font-semibold">{room.roomName}</h3>
            <p className="mt-0.5 flex items-center gap-1.5 truncate text-sm text-muted">
              <MapPin className="size-4 shrink-0" aria-hidden="true" />
              {where}
            </p>
          </div>

          <p className="flex items-center gap-1.5 text-sm">
            <Users className="size-4 text-muted" aria-hidden="true" />
            {room.capacity} people
          </p>

          {visible.length > 0 && (
            <ul aria-label="Equipment" className="mt-auto flex flex-wrap items-center gap-1.5">
              {visible.map((key) => {
                const { label, icon: Icon } = equipmentInfo(key);
                return (
                  <li key={key}>
                    <span
                      role="img"
                      aria-label={label}
                      title={label}
                      className="grid size-8 place-items-center rounded-lg bg-glass-strong"
                    >
                      <Icon className="size-4" aria-hidden="true" />
                    </span>
                  </li>
                );
              })}
              {hidden > 0 && <li className="text-xs text-muted">+{hidden}</li>}
            </ul>
          )}
        </div>
      </GlassCard>
    </Link>
  );
}