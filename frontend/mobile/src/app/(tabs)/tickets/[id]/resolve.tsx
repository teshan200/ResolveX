import { router, useLocalSearchParams } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useRef, useState } from 'react';
import { Alert, Pressable, StyleSheet, Text, View } from 'react-native';

import { DetailAppBar } from '@/components/detail-app-bar';
import { ResolveForm } from '@/components/tickets/resolve-form';
import { Brand, InterFonts, Spacing } from '@/constants/theme';
import { useTicket } from '@/hooks/use-ticket';
import { useTicketsRepository } from '@/hooks/use-tickets-repository';
import type { TicketsRepository } from '@/services/tickets/repository';
import { canUpdateProgress } from '@/utils/ticket-progress';
import { failureMessage } from '@/utils/tickets';

const FIGMA_STATUS_BAR_HEIGHT = 44;

function goBack() {
  if (router.canGoBack()) {
    router.back();
  } else {
    router.replace('/tickets');
  }
}

// Figma prototype flow: Resolve → Tickets. Replaces this screen so Back doesn't return to the form.
function goToTickets() {
  router.replace('/tickets');
}

export default function ResolveTicketScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const repository = useTicketsRepository();
  const { status, ticket } = useTicket(id);
  const [saving, setSaving] = useState(false);
  const submitting = useRef(false);

  async function submit(action: (tickets: TicketsRepository) => Promise<void>, failureTitle: string) {
    if (!repository || submitting.current) {
      return;
    }
    submitting.current = true;
    setSaving(true);
    try {
      await action(repository);
      goToTickets();
    } catch (error) {
      submitting.current = false;
      setSaving(false);
      Alert.alert(failureTitle, failureMessage(error));
    }
  }

  return (
    <View style={styles.container}>
      <StatusBar style="dark" />
      <DetailAppBar
        title="Resolve ticket"
        subtitle={ticket ? `${ticket.ticketNumber} · ${ticket.title}` : 'Ticket'}
        onBack={goBack}
      />
      {status === 'ready' && ticket ? (
        canUpdateProgress(ticket) ? (
          <ResolveForm
            ticket={ticket}
            saving={saving}
            onDiscard={goBack}
            onResolve={(resolution) =>
              submit(
                (tickets) => tickets.resolveTicket(ticket.id, resolution),
                'Ticket not resolved',
              )
            }
            onEscalate={(request) =>
              submit(
                (tickets) => tickets.escalateTicket(ticket.id, request),
                'Ticket not escalated',
              )
            }
          />
        ) : (
          <Message text="This ticket can’t be resolved right now." onBack={goBack} />
        )
      ) : status === 'loading' ? (
        <Message text="Loading ticket…" />
      ) : status === 'notFound' ? (
        <Message text="We couldn’t find this ticket." onBack={goBack} />
      ) : (
        <Message text="Couldn’t load this ticket." onBack={goBack} />
      )}
    </View>
  );
}

function Message({ text, onBack }: { text: string; onBack?: () => void }) {
  return (
    <View style={styles.message}>
      <Text style={styles.messageText}>{text}</Text>
      {onBack && (
        <Pressable accessibilityRole="button" onPress={onBack}>
          <Text style={styles.messageAction}>Go back</Text>
        </Pressable>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: Brand.bgCanvas,
    paddingTop: FIGMA_STATUS_BAR_HEIGHT,
  },
  message: {
    alignItems: 'center',
    gap: Spacing.two,
    padding: Spacing.four,
    paddingTop: Spacing.five,
  },
  messageText: {
    fontFamily: InterFonts.regular,
    fontSize: 14,
    lineHeight: 20,
    color: Brand.textSecondary,
    textAlign: 'center',
  },
  messageAction: {
    fontFamily: InterFonts.medium,
    fontSize: 13,
    color: Brand.textLink,
  },
});
