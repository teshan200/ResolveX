import { Stack } from 'expo-router';

// Keeps ticket sub-screens (such as "Update progress") inside the Tickets tab, so the shared
// bottom navigation stays visible with Tickets active, and Back returns to the list.
// Deep links into a ticket keep the list underneath.
export const unstable_settings = {
  anchor: 'index',
};

export default function TicketsLayout() {
  return (
    <Stack screenOptions={{ headerShown: false }}>
      {/* The list must be declared first. Otherwise the claim sheet counts as the first screen and
          gets loaded, without a ticket id, underneath screens opened from Home or Alerts. */}
      <Stack.Screen name="index" />
      <Stack.Screen
        name="[id]/claim"
        options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }}
      />
    </Stack>
  );
}
