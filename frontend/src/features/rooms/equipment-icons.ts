import {
  Cable,
  Camera,
  Laptop,
  Mic,
  Monitor,
  Package,
  Phone,
  Plug,
  Presentation,
  Projector,
  Speaker,
  Tv,
  Video,
  Wifi,
  type LucideIcon,
} from 'lucide-react';

export interface EquipmentIconInfo {
  label: string;
  icon: LucideIcon;
}

// the icon keys an administrator picks when adding equipment to a room
const known: Record<string, EquipmentIconInfo> = {
  projector: { label: 'Projector', icon: Projector },
  presentation: { label: 'Whiteboard', icon: Presentation },
  monitor: { label: 'Screen', icon: Monitor },
  tv: { label: 'TV', icon: Tv },
  mic: { label: 'Microphone', icon: Mic },
  video: { label: 'Video conferencing', icon: Video },
  speaker: { label: 'Speakers', icon: Speaker },
  wifi: { label: 'Wi-Fi', icon: Wifi },
  cable: { label: 'Cables', icon: Cable },
  plug: { label: 'Power', icon: Plug },
  phone: { label: 'Conference phone', icon: Phone },
  laptop: { label: 'Laptop', icon: Laptop },
  camera: { label: 'Camera', icon: Camera },
};

export const filterableIcons: string[] = Object.keys(known);

/** An icon key this application does not know still gets a name and a generic icon. */
export function equipmentInfo(key: string): EquipmentIconInfo {
  return known[key] ?? { label: key, icon: Package };
}