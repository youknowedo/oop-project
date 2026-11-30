package it.chalmers.commit.model;

import java.time.LocalDateTime;

public enum EventStatus {
    DRAFT {
        @Override
        EventStatus publish(LocalDateTime now, LocalDateTime startDate) {
            if (!now.isBefore(startDate)) {
                throw new IllegalStateException("An event must start in the future to be published");
            }
            return PUBLISHED;
        }

        @Override
        boolean canEdit(LocalDateTime now, LocalDateTime startDate) {
            return true;
        }
    },
    PUBLISHED {
        @Override
        EventStatus atTime(LocalDateTime now, LocalDateTime endDate) {
            return now.isBefore(endDate) ? PUBLISHED : FINISHED;
        }

        @Override
        EventStatus cancel(LocalDateTime now, LocalDateTime startDate) {
            if (!now.isBefore(startDate)) {
                throw new IllegalStateException("Only published events can be cancelled before they start");
            }
            return CANCELLED;
        }

        @Override
        boolean canEdit(LocalDateTime now, LocalDateTime startDate) {
            return now.isBefore(startDate);
        }

        @Override
        void validateNewStartDate(LocalDateTime now, LocalDateTime startDate) {
            if (!now.isBefore(startDate)) {
                throw new IllegalArgumentException("A published event must start in the future");
            }
        }

        @Override
        boolean canSignup(LocalDateTime now, LocalDateTime signupDeadline) {
            return now.isBefore(signupDeadline);
        }

        @Override
        boolean canCancelSignup(LocalDateTime now, LocalDateTime startDate) {
            return now.isBefore(startDate);
        }
    },
    CANCELLED,
    FINISHED;
    //ABORTED: if you want to abort event while it is happening
    //         alternative: be able to cancel event while it is happening

    EventStatus publish(LocalDateTime now, LocalDateTime startDate) {
        throw new IllegalStateException("Only draft events can be published");
    }

    EventStatus atTime(LocalDateTime now, LocalDateTime endDate) {
        return this;
    }

    EventStatus cancel(LocalDateTime now, LocalDateTime startDate) {
        throw new IllegalStateException("Only published events can be cancelled before they start");
    }

    void requireEditable(LocalDateTime now, LocalDateTime startDate) {
        if (!canEdit(now, startDate)) {
            throw new IllegalStateException("Only drafts and published events that have not started can be updated");
        }
    }

    boolean canEdit(LocalDateTime now, LocalDateTime startDate) {
        return false;
    }

    void validateNewStartDate(LocalDateTime now, LocalDateTime startDate) {
        // Only published events require a future start date.
    }

    boolean canSignup(LocalDateTime now, LocalDateTime signupDeadline) {
        return false;
    }

    boolean canCancelSignup(LocalDateTime now, LocalDateTime startDate) {
        return false;
    }
}
