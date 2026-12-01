package it.chalmers.commit.model;

import java.time.LocalDateTime;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** An event with lifecycle rules, attendee signups and a FIFO waiting queue. */
public final class Event {
    private final String id;
    private final User poster;
    private String name;
    private String description;
    private LocalDateTime date;
    private LocalDateTime endDate;
    private LocalDateTime signupDeadline;
    private int capacity;
    private EventStatus status = EventStatus.DRAFT;

    // Keying signups by user ID prevents duplicates, even across User instances.
    private final Map<String, Signup> attendees = new LinkedHashMap<>();
    // LinkedHashMap preserves arrival order and supports fast removal by user ID.
    private final Map<String, Signup> queue = new LinkedHashMap<>();

    public Event(String id, User poster, String name, String description,
                 LocalDateTime date, LocalDateTime endDate, int capacity, LocalDateTime signupDeadline) {
        this.id = requireText(id, "ID");
        this.poster = Objects.requireNonNull(poster, "Poster is required");
        this.updateEvent(name, description, date, endDate, capacity, signupDeadline);
    }

    public void cancelEvent() {
        this.status = getStatus().cancel(LocalDateTime.now(), date);
    }

    // Apply the new capacity before promoting waiting guests into available spots.
    // A null deadline means signups remain open until the event starts.
    // dependent on queue
    public void updateEvent(String name, String description, LocalDateTime date,
                            LocalDateTime endDate, int capacity, LocalDateTime signupDeadline) {
        EventStatus currentStatus = getStatus();
        LocalDateTime now = LocalDateTime.now();

        currentStatus.requireEditable(now, this.date);

        requireText(name, "Name");
        Objects.requireNonNull(description, "Description is required");
        Objects.requireNonNull(date, "Event date is required");
        Objects.requireNonNull(endDate, "Event end date is required");

        if (!endDate.isAfter(date)) {
            throw new IllegalArgumentException("Event end date must be after the start date");
        }

        LocalDateTime deadline = signupDeadline == null ? date : signupDeadline;

        if (deadline.isAfter(date)) {
            throw new IllegalArgumentException("Signup deadline cannot be after the event starts");
        }

        if (capacity <= 0 || capacity < attendees.size()) {
            throw new IllegalArgumentException("Capacity must be positive and fit all attendees");
        }
        
        currentStatus.validateNewStartDate(now, date);

        this.name = name;
        this.description = description;
        this.date = date;
        this.endDate = endDate;
        this.capacity = capacity;
        this.signupDeadline = deadline;
        fillAvailableSpots();
    }

    public void publishEvent() {
        this.status = getStatus().publish(LocalDateTime.now(), date);
    }

    // Only confirmed attendees count toward capacity.
    public int getAvailableSpots() {
        return capacity - attendees.size();
    }

    public boolean canSignup() {
        return getStatus().canSignup(LocalDateTime.now(), signupDeadline);
    }

    // Check the queue for duplicate signups and enqueue the guest when the event is full.
    // dependent on queue
    public Signup signUp(User guest, Info info) {
        if (!canSignup()) {
            throw new IllegalStateException("Signups are closed for this event");
        }

        String userId = requireUserId(guest);
        if (attendees.containsKey(userId) || queue.containsKey(userId)) {
            throw new IllegalArgumentException("User is already registered or queued");
        }

        Objects.requireNonNull(info, "Signup info is required");
        // 'this' is the event the guest is signing up for.
        Signup signup = new Signup(guest, this, info);
        if (getAvailableSpots() > 0) {
            attendees.put(userId, signup);
        } else {
            queue.put(userId, signup);
        }
        return signup;
    }

    // Remove a queued guest by ID, or promote waiting guests when an attendee cancels.
    // dependent on queue
    public void cancelSignup(User guest) {
        if (!getStatus().canCancelSignup(LocalDateTime.now(), date)) {
            throw new IllegalStateException("Signups can only be cancelled before the event starts");
        }

        String userId = requireUserId(guest);
        if (attendees.remove(userId) != null) {
            fillAvailableSpots();
        } else if (queue.remove(userId) == null) {
            throw new IllegalArgumentException("User is not registered or queued");
        }
    }

    // Promote waiting signups in arrival order until all spots are filled or the queue is empty.
    // dependent on queue
    private void fillAvailableSpots() {
        Iterator<Map.Entry<String, Signup>> iterator = queue.entrySet().iterator();
        while (getAvailableSpots() > 0 && iterator.hasNext()) {
            Map.Entry<String, Signup> next = iterator.next();
            attendees.put(next.getKey(), next.getValue());
            iterator.remove();
        }
    }

    private static String requireUserId(User user) {
        Objects.requireNonNull(user, "User is required");
        // The same user must keep the same ID across instances and signup/cancellation calls.
        return requireText(user.getId(), "User ID");
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }

    public String getId() {
        return id;
    }

    public User getPoster() {
        return poster;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getDate() {
        return date;
    }

    public LocalDateTime getEndDate() {
        return endDate;
    }

    public LocalDateTime getSignupDeadline() {
        return signupDeadline;
    }

    public int getCapacity() {
        return capacity;
    }

    public EventStatus getStatus() {
        this.status = this.status.atTime(LocalDateTime.now(), endDate);
        return this.status;
    }

    // Immutable snapshots keep callers from bypassing signup rules.
    public List<Signup> getAttendees() {
        return List.copyOf(attendees.values());
    }

    // Return a snapshot of the queue in arrival order.
    // dependent on queue
    public List<Signup> getQueue() {
        return List.copyOf(queue.values());
    }
}
