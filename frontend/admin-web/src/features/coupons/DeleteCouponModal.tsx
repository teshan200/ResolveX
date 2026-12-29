import { useState } from 'react'
import { Button, Modal } from '../../components/ui'
import type { Coupon } from '../../types/coupon'

interface DeleteCouponModalProps {
  // The coupon to delete, or null when closed.
  coupon: Coupon | null
  onClose: () => void
  onConfirm: (coupon: Coupon) => Promise<void>
}

export function DeleteCouponModal({ coupon, onClose, onConfirm }: DeleteCouponModalProps) {
  const [deleting, setDeleting] = useState(false)
  const [failure, setFailure] = useState('')
  if (!coupon) return null

  const used = coupon.redemptions.length
  const handleDelete = async () => {
    setDeleting(true)
    setFailure('')
    try {
      await onConfirm(coupon)
    } catch (error) {
      setFailure((error as Error).message)
    } finally {
      setDeleting(false)
    }
  }

  return (
    <Modal
      open
      title={`Delete ${coupon.code}?`}
      onClose={onClose}
      footer={
        <>
          <Button variant="outline" className="font-semibold!" onClick={onClose}>
            Cancel
          </Button>
          <Button variant="destructive" className="font-semibold!" loading={deleting} onClick={handleDelete}>
            Delete coupon
          </Button>
        </>
      }
    >
      <p className="text-sm leading-5 text-content-secondary">
        The code stops working straight away and the coupon disappears from this list.
        {used > 0
          ? ` ${used} ${used === 1 ? 'company' : 'companies'} already used it and keep ${used === 1 ? 'its' : 'their'} discount.`
          : ' Nobody has used it yet.'}{' '}
        This cannot be undone.
      </p>
      {failure && (
        <p role="alert" className="text-[13px] leading-4.5 text-danger-fg">
          {failure}
        </p>
      )}
      <p className="text-[13px] leading-4.5 text-content-tertiary">
        To stop it for a while and use it again later, pause it instead.
      </p>
    </Modal>
  )
}
