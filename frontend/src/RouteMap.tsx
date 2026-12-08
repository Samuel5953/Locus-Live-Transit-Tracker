import { useEffect, useRef } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';

export interface MapStop {
  id: string;
  code: string | null;
  name: string | null;
  latitude: number | null;
  longitude: number | null;
}

export interface MapVehicle {
  id: string;
  label: string;
  latitude: number | null;
  longitude: number | null;
  stale: boolean;
}

interface RouteMapProps {
  stops?: MapStop[];
  vehicles: MapVehicle[];
  ariaLabel?: string;
}

const EMPTY_STOPS: MapStop[] = [];

function popupElement(title: string, subtitle: string): HTMLElement {
  const container = document.createElement('div');
  const strong = document.createElement('strong');
  strong.textContent = title;
  const detail = document.createElement('div');
  detail.textContent = subtitle;
  container.appendChild(strong);
  container.appendChild(detail);
  return container;
}

export default function RouteMap({
  stops = EMPTY_STOPS,
  vehicles,
  ariaLabel = 'Route map',
}: RouteMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const layerRef = useRef<L.LayerGroup | null>(null);

  useEffect(() => {
    if (!containerRef.current) {
      return;
    }
    const map = L.map(containerRef.current, { scrollWheelZoom: true });
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; OpenStreetMap contributors',
    }).addTo(map);
    map.setView([20.5937, 78.9629], 5);
    mapRef.current = map;
    layerRef.current = L.layerGroup().addTo(map);

    return () => {
      map.remove();
      mapRef.current = null;
      layerRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    const layer = layerRef.current;
    if (!map || !layer) {
      return;
    }
    layer.clearLayers();

    const stopPoints = stops.filter(
      (stop): stop is MapStop & { latitude: number; longitude: number } =>
        stop.latitude !== null && stop.longitude !== null,
    );
    const stopLatLngs = stopPoints.map((stop) => L.latLng(stop.latitude, stop.longitude));

    if (stopLatLngs.length > 1) {
      L.polyline(stopLatLngs, { color: '#4f8cff', weight: 4, opacity: 0.75 }).addTo(layer);
    }

    stopPoints.forEach((stop) => {
      L.circleMarker([stop.latitude, stop.longitude], {
        radius: 7,
        color: '#9dbaff',
        weight: 2,
        fillColor: '#0b1720',
        fillOpacity: 1,
      })
        .bindPopup(popupElement(stop.name ?? stop.code ?? 'Stop', stop.code ?? ''))
        .addTo(layer);
    });

    const vehicleLatLngs: L.LatLng[] = [];
    vehicles.forEach((vehicle) => {
      if (vehicle.latitude === null || vehicle.longitude === null) {
        return;
      }
      const point = L.latLng(vehicle.latitude, vehicle.longitude);
      vehicleLatLngs.push(point);
      L.circleMarker(point, {
        radius: 9,
        color: vehicle.stale ? '#ff7a7a' : '#2acbab',
        weight: 2,
        fillColor: vehicle.stale ? '#ff7a7a' : '#2acbab',
        fillOpacity: 0.7,
      })
        .bindPopup(popupElement(vehicle.label, vehicle.stale ? 'GPS stale' : 'Live'))
        .addTo(layer);
    });

    const allPoints = [...stopLatLngs, ...vehicleLatLngs];
    if (allPoints.length === 1) {
      map.setView(allPoints[0], 13);
    } else if (allPoints.length > 1) {
      map.fitBounds(L.latLngBounds(allPoints).pad(0.2));
    }
  }, [stops, vehicles]);

  return <div ref={containerRef} className="leaflet-map" role="region" aria-label={ariaLabel} />;
}
