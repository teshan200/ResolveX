import { router, useLocalSearchParams } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useRef, useState } from 'react';
import { Alert, Pressable, StyleSheet, Text, View } from 'react-native';

import { DetailAppBar } from '@/components/detail-app-bar';
import { ProgressForm } from '@/components/tickets/progress-form';
import { Brand, InterFonts, Spacing } from '@/constants/theme';
import { useTicket } from '@/hooks/use-ticket';
import { useTicketsRepository } from '@/hooks/use-tickets-repository';
import type { TicketProgressUpdate } from '@/types/ticket';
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

export default function UpdateProgressScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const repository = useTicketsRepository();
  const { status, ticket } = useTicket(id);
  const [saving, setSaving] = useState(false);
  const submitting = useRef(false);

  async function handleSubmit(update: TicketProgressUpdate) {
    if (!repository || !ticket || submitting.current) {
      return;
    }
    submitting.current = true;
    setSaving(true);
    try {
      await repository.updateProgress(ticket.id, update);
      goBack();
    } catch (error) {
      submitting.current = false;
      setSaving(false);
      Alert.alert('Update not saved', failureMessage(error));
    }
  }

  return (
    <View style={styles.container}>
      <StatusBar style="dark" />
      <DetailAppBar
        title="Update progress"
        subtitle={ticket ? `${ticket.ticketNumber} · ${ticket.title}` : 'Ticket'}
        onBack={goBack}
      />
      {status === 'ready' && ticket ? (
        canUpdateProgress(ticket) ? (
          <ProgressForm ticket={ticket} saving={saving} onSubmit={handleSubmit} />
        ) : (
          <Message text="This ticket can’t be updated right now." onBack={goBack} />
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
