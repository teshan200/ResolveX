import { Image } from 'expo-image';
import { StyleSheet, Text, View } from 'react-native';

import { Brand, InterFonts, Radius, TicketColors } from '@/constants/theme';
import { useNow } from '@/hooks/use-now';
import type { TicketDeadline } from '@/types/ticket';
import { formatClock, getSla } from '@/utils/sla';

const RESOLVE_BORDER = '#fecaca';
const WARNING_BORDER = '#fde68a';
const WARNING_SOLID = '#d97706';

/** The deadline that counts now, with its live countdown. */
export function SlaCard({ deadline }: { deadline: TicketDeadline }) {
  const { state, label, elapsedSeconds, totalSeconds } = getSla(deadline, useNow());
  // The resolution timer is always red, whatever the SLA state.
  const isResolve = deadline.kind === 'resolve';
  const colors = TicketColors.sla[isResolve ? 'breached' : state];
  const isWarning = !isResolve && state === 'warning';
  const progress = Math.min(1, Math.max(0, elapsedSeconds / totalSeconds));

  return (
    <View
      style={[
        styles.card,
        {
          backgroundColor: colors.bg,
          borderColor: isResolve ? RESOLVE_BORDER : isWarning ? WARNING_BORDER : Brand.borderSubtle,
        },
      ]}>
      <View style={styles.top}>
        <View style={styles.label}>
          <Image
            source={require('@/assets/images/tickets/detail-timer.svg')}
            style={styles.icon}
            contentFit="contain"
          />
          <Text style={[styles.labelText, { color: colors.fg }]}>
            {isResolve ? 'Resolve within' : 'Claim within'}
          </Text>
        </View>
        <Text style={[styles.countdown, { color: colors.fg }]}>
          {state === 'breached' ? label : formatClock(totalSeconds - elapsedSeconds)}
        </Text>
      </View>
      <View style={styles.track}>
        <View
          style={[
            styles.fill,
            { width: `${progress * 100}%`, backgroundColor: isWarning ? WARNING_SOLID : colors.fg },
          ]}
        />
      </View>
      <View style={styles.meta}>
        <Text style={styles.metaText}>
          Elapsed {formatClock(elapsedSeconds)} of {formatClock(totalSeconds)}
        </Text>
        <Text style={styles.metaText}>
          {state === 'breached' ? 'Escalating to the next level' : 'Then goes to the next level'}
        </Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    gap: 12,
    padding: 16,
    borderWidth: 1,
    borderRadius: Radius.xl,
  },
  top: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  label: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  icon: {
    width: 18,
    height: 18,
  },
  labelText: {
    fontFamily: InterFonts.semiBold,
    fontSize: 14,
    lineHeight: 20,
  },
  countdown: {
    fontFamily: InterFonts.semiBold,
    fontSize: 20,
    lineHeight: 28,
    letterSpacing: -0.05,
  },
  track: {
    height: 8,
    overflow: 'hidden',
    backgroundColor: Brand.bgMuted,
    borderRadius: 999,
  },
  fill: {
    height: 8,
    borderRadius: 999,
  },
  meta: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    gap: 8,
  },
  metaText: {
    flexShrink: 1,
    fontFamily: InterFonts.medium,
    fontSize: 12,
    lineHeight: 16,
    color: Brand.textSecondary,
  },
});
