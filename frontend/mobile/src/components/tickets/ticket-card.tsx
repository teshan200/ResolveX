import { Image } from 'expo-image';
import type { ImageSource } from 'expo-image';
import { Pressable, StyleSheet, Text, View } from 'react-native';

import { PriorityBadge, SlaTimer, StatusBadge } from '@/components/tickets/ticket-badges';
import { Brand, InterFonts, MonoFonts, Radius, Spacing, TicketColors } from '@/constants/theme';
import { useNow } from '@/hooks/use-now';
import type { TicketStatus, TicketSummary } from '@/types/ticket';
import { getSlaState } from '@/utils/sla';

export type TicketActionId = 'claim' | 'update' | 'resolve' | 'viewOnly';

type TicketCardProps = {
  ticket: TicketSummary;
  /** Called when the card is pressed. */
  onPress?: (ticket: TicketSummary) => void;
  /** Makes the action button pressable for the actions that have a handler. */
  actionHandlers?: Partial<Record<TicketActionId, (ticket: TicketSummary) => void>>;
};

type TicketAction = {
  id: TicketActionId;
  label: string;
  variant: 'primary' | 'subtle' | 'disabled';
  chevron: ImageSource;
};

const CHEVRON_GREEN = require('@/assets/images/home/chevron-right-green.svg');
const CHEVRON_WHITE = require('@/assets/images/home/chevron-right-white.svg');

// The primary buttons use the green chevron exactly as the Figma instances do (it sits on the
// green button, so it is not visible there).
const ACTIONS: Partial<Record<TicketStatus, TicketAction>> = {
  assigned: { id: 'claim', label: 'Claim', variant: 'primary', chevron: CHEVRON_GREEN },
  claimed: { id: 'update', label: 'Update', variant: 'subtle', chevron: CHEVRON_GREEN },
  inProgress: { id: 'resolve', label: 'Resolve', variant: 'primary', chevron: CHEVRON_GREEN },
};

const VIEW_ONLY: TicketAction = {
  id: 'viewOnly',
  label: 'View only',
  variant: 'disabled',
  chevron: CHEVRON_WHITE,
};

/**
 * Per the Figma note, escalated and SLA-breached tickets are view only. Resolved and closed
 * tickets have no action.
 */
function getAction(ticket: TicketSummary, now: number): TicketAction | null {
  if (ticket.status === 'resolved' || ticket.status === 'closed') {
    return null;
  }
  if (ticket.status === 'escalated' || getSlaState(ticket, now) === 'breached') {
    return VIEW_ONLY;
  }
  return ACTIONS[ticket.status] ?? null;
}

const ACTION_STYLES = {
  primary: { container: 'actionPrimary', text: 'actionTextPrimary' },
  subtle: { container: 'actionSubtle', text: 'actionTextSubtle' },
  disabled: { container: 'actionDisabled', text: 'actionTextDisabled' },
} as const;

export function TicketCard({ ticket, onPress, actionHandlers }: TicketCardProps) {
  const now = useNow(ticket.deadline !== null);
  const action = getAction(ticket, now);
  const onActionPress = action ? actionHandlers?.[action.id] : undefined;

  return (
    // The action button is a sibling of the card Pressable (absolutely positioned over the footer),
    // because nesting a <button> inside a <button> is invalid HTML on web.
    <View style={styles.card}>
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`${ticket.ticketNumber} ${ticket.title}, ${ticket.priority} priority`}
      disabled={!onPress}
      onPress={() => onPress?.(ticket)}
      style={styles.cardPress}>
      <View style={[styles.stripe, { backgroundColor: TicketColors.priority[ticket.priority].solid }]} />
      <View style={styles.body}>
        <View style={styles.meta}>
          <View style={styles.idAndPriority}>
            <Text style={styles.ticketNumber}>{ticket.ticketNumber}</Text>
            <PriorityBadge priority={ticket.priority} />
          </View>
          {ticket.deadline && <SlaTimer deadline={ticket.deadline} />}
        </View>

        <View style={styles.titleBlock}>
          <Text style={styles.title} numberOfLines={2}>
            {ticket.title}
          </Text>
          <View style={styles.location}>
            <Image
              source={require('@/assets/images/home/store.svg')}
              style={styles.locationIcon}
              contentFit="contain"
            />
            <Text style={styles.locationText}>{ticket.branchName}</Text>
            {ticket.servicePoint !== null && (
              <>
                <Text style={styles.locationDot}>·</Text>
                <Image
                  source={require('@/assets/images/home/utensils.svg')}
                  style={styles.locationIcon}
                  contentFit="contain"
                />
                <Text style={styles.locationText}>{ticket.servicePoint}</Text>
              </>
            )}
          </View>
        </View>

        <View style={[styles.footer, action ? styles.footerWithAction : null]}>
          <StatusBadge status={ticket.status} />
        </View>
      </View>
    </Pressable>
    {action && (
      <Pressable
        accessibilityRole={onActionPress ? 'button' : undefined}
        accessibilityLabel={onActionPress ? `${action.label} ${ticket.ticketNumber}` : undefined}
        disabled={!onActionPress}
        onPress={() => onActionPress?.(ticket)}
        style={[
          styles.action,
          styles.actionPosition,
          styles[ACTION_STYLES[action.variant].container],
        ]}>
        <Text style={[styles.actionText, styles[ACTION_STYLES[action.variant].text]]}>
          {action.label}
        </Text>
        <Image source={action.chevron} style={styles.actionIcon} contentFit="contain" />
      </Pressable>
    )}
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    overflow: 'hidden',
    backgroundColor: Brand.bgSurface,
    borderWidth: 1,
    borderColor: Brand.borderDefault,
    borderRadius: Radius.lg,
    boxShadow: '0px 1px 2px 0px rgba(11, 19, 18, 0.05)',
  },
  cardPress: {
    flexDirection: 'row',
    alignItems: 'stretch',
  },
  footerWithAction: {
    minHeight: 32,
  },
  actionPosition: {
    position: 'absolute',
    right: Spacing.three,
    bottom: Spacing.three,
  },
  stripe: {
    width: 4,
  },
  body: {
    flex: 1,
    gap: 12,
    padding: Spacing.three,
  },
  meta: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  idAndPriority: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: Spacing.two,
  },
  ticketNumber: {
    fontFamily: MonoFonts.medium,
    fontSize: 13,
    lineHeight: 20,
    color: Brand.textPrimary,
  },
  titleBlock: {
    gap: Spacing.one,
  },
  title: {
    fontFamily: InterFonts.semiBold,
    fontSize: 16,
    lineHeight: 24,
    color: Brand.textPrimary,
  },
  location: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
  },
  locationIcon: {
    width: 14,
    height: 14,
  },
  locationText: {
    fontFamily: InterFonts.regular,
    fontSize: 13,
    lineHeight: 18,
    color: Brand.textSecondary,
  },
  locationDot: {
    fontFamily: InterFonts.regular,
    fontSize: 13,
    lineHeight: 18,
    color: Brand.textTertiary,
  },
  footer: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  action: {
    height: 32,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingHorizontal: 12,
    borderRadius: Radius.md,
  },
  actionPrimary: {
    backgroundColor: Brand.bgBrand,
  },
  actionSubtle: {
    backgroundColor: Brand.bgBrandSubtle,
  },
  actionDisabled: {
    backgroundColor: Brand.bgMuted,
    borderWidth: 1,
    borderColor: Brand.borderSubtle,
  },
  actionText: {
    fontFamily: InterFonts.medium,
    fontSize: 13,
    lineHeight: 18,
  },
  actionTextPrimary: {
    color: Brand.textOnBrand,
  },
  actionTextSubtle: {
    color: Brand.textBrand,
  },
  actionTextDisabled: {
    color: Brand.textDisabled,
  },
  actionIcon: {
    width: 16,
    height: 16,
  },
});
