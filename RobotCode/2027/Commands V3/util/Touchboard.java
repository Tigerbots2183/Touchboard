// Library Version 2.4-27:CV3

package first.robot.util;

import java.util.HashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import org.wpilib.networktables.BooleanPublisher;
import org.wpilib.networktables.BooleanSubscriber;
import org.wpilib.networktables.DoublePublisher;
import org.wpilib.networktables.DoubleSubscriber;
import org.wpilib.networktables.NetworkTable;
import org.wpilib.networktables.NetworkTableInstance;
import org.wpilib.networktables.PubSubOption;
import org.wpilib.networktables.StringSubscriber;
import org.wpilib.command3.Command;
import org.wpilib.command3.Coroutine;
import org.wpilib.command3.Scheduler;
import org.wpilib.command3.Trigger;

public class Touchboard {

    private static final NetworkTableInstance inst = NetworkTableInstance.getDefault();
    private static final NetworkTable datatable = inst.getTable("touchboard");

    public Touchboard() {
    }

    // Action Button Methods

    /**
     * Runs the given command when the action button is pressed. The command will
     * run until it is finished, canceled, or the button is released.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command to run when the button is pressed.
     * @return The trigger for the action button.
     */
    public static Trigger bindActionButton(String topic, Command command) {

        datatable.getBooleanTopic(topic).publish();
        final BooleanSubscriber dataSubscriber = datatable.getBooleanTopic(topic).subscribe(false);

        return new Trigger(() -> dataSubscriber.get()).whileTrue(command);
    }

    /**
     * Runs the given command when the action button is pressed. The command that
     * will be proxied and will run until it is finished, canceled, or the button is
     * released.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will be proxied to run when the button is
     *                pressed.
     * @return The trigger for the action button.
     */
    public static Trigger bindActionButton(String topic, Supplier<Command> command) {

        datatable.getBooleanTopic(topic).publish();
        final BooleanSubscriber dataSubscriber = datatable.getBooleanTopic(topic).subscribe(false);

        String key = nextBindingKey(topic);

        return new Trigger(() -> dataSubscriber.get())
                .whileTrue(Command.noRequirements((coro) -> {
                    Command next = command.get();
                    if (next != null) {
                        coro.await(next);
                    }
                }).withPriority(Command.LOWEST_PRIORITY).named("TouchboardProxier: " + key));
    }

    /**
     * Runs the given runnable repeatedly when the action button is pressed. The
     * runnable will run until it is finished, canceled, or the button is released.
     * 
     * @param topic    The topic assigned in touchboard.
     * @param runnable The runnable that repeats when the button is pressed.
     * @return The trigger for the action button.
     */
    public static Trigger bindActionButton(String topic, Runnable runnable) {
        String key = nextBindingKey(topic);

        return bindActionButton(topic, Command.noRequirements((coro) -> {
            while (true) {
                runnable.run();
                coro.yield();
            }
        }).named("TouchboardRunnable: " + key));
    }

    // Toggle Button Methods

    /**
     * Runs the given command when the toggle button is pressed. The command that
     * will be proxied and will run until it is finished, canceled, or the button is
     * toggled off.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will be proxied to run when the button is
     *                pressed.
     * @return The trigger for the toggle button.
     */
    public static Trigger bindToggleButton(String topic, Command command) {
        return bindToggleButton(topic, () -> command);
    }

    /**
     * Runs the given command when the toggle button is pressed. The command that
     * will be proxied and will run until it is finished, canceled, or the button is
     * toggled off.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will be proxied to run when the button is
     *                pressed.
     * @return The trigger for the toggle button.
     */
    public static Trigger bindToggleButton(String topic, Supplier<Command> command) {
        datatable.getBooleanTopic(topic).publish();

        BooleanSubscriber queueSubscriber = datatable.getBooleanTopic(topic).subscribe(
                false,
                PubSubOption.pollStorage(2),
                PubSubOption.KEEP_DUPLICATES);

        BooleanSubscriber valueSubscriber = datatable.getBooleanTopic(topic).subscribe(false);

        String key = nextBindingKey(topic);

        return bindRestartingTrigger(
                () -> queueSubscriber.readQueueValues().length > 0,
                command,
                valueSubscriber::get,
                null,
                "TouchboardProxier: " + key);
    }

    /**
     * Runs the given runnable repeatedly when the toggle button is pressed. The
     * runnable will run until it is finished, canceled, or the button is toggled
     * off.
     * 
     * @param topic    The topic assigned in touchboard.
     * @param runnable The runnable that repeats when the button is pressed.
     * @return The trigger for the toggle button.
     */
    public static Trigger bindToggleButton(String topic, Runnable runnable) {
        String key = nextBindingKey(topic);

        return bindToggleButton(topic, Command.noRequirements((coro) -> {
            while (true) {
                runnable.run();
                coro.yield();
            }
        }).named("TouchboardRunnable: " + key));

    }

    // One Shot Button methods

    /**
     * Runs the given command once when the one shot button is pressed. The command
     * will run until it is finished or canceled.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command to run when the button is pressed.
     * @return The trigger for the one shot button.
     */
    public static Trigger bindOneShotButton(String topic, Command command) {

        final BooleanPublisher dataPublisher = datatable.getBooleanTopic(topic).publish();
        final BooleanSubscriber dataSubscriber = datatable.getBooleanTopic(topic).subscribe(false);

        Trigger trigger = new Trigger(() -> dataSubscriber.get());

        String key = nextBindingKey(topic);

        return trigger
                .ifTrue(command)
                .ifTrue(Command.noRequirements((coro) -> dataPublisher.set(false))
                        .named("TouchboardResetter: " + key));
    }

    /**
     * Runs the given command once when the one shot button is pressed. The command
     * that will be proxied will run until it is finished or canceled.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will be proxied to run when the button is
     *                pressed.
     * @return The trigger for the one shot button.
     */
    public static Trigger bindOneShotButton(String topic, Supplier<Command> command) {

        final BooleanPublisher dataPublisher = datatable.getBooleanTopic(topic).publish();
        final BooleanSubscriber dataSubscriber = datatable.getBooleanTopic(topic).subscribe(false);

        String key = nextBindingKey(topic);

        return bindRestartingTrigger(
                dataSubscriber::get,
                command,
                () -> true,
                () -> dataPublisher.set(false),
                "TouchboardProxier: " + key);

    }

    /**
     * Runs the given runnable once when the one shot button is pressed. The
     * runnable will run until it is finished or canceled.
     * 
     * @param topic    The topic assigned in touchboard.
     * @param runnable The runnable that runs once when the button is pressed.
     * @return The trigger for the one shot button.
     */
    public static Trigger bindOneShotButton(String topic, Runnable runnable) {
        String key = nextBindingKey(topic);
        return bindOneShotButton(topic, Command.noRequirements((coro) -> {
            runnable.run();
        }).named("TouchboardRunnable: " + key));
    }

    private static HashMap<String, BooleanSubscriber> BooleanSubscriberMap = new HashMap<String, BooleanSubscriber>();

    // BUTTON value getter

    /**
     * Gets the boolean value of the given topic. This method will not duplicate the
     * subscriber and can be called repeatedly.
     * 
     * @param topic The topic assigned in touchboard.
     * @return The boolean value of the given topic.
     */
    public static boolean getBooleanValue(String topic) {
        return BooleanSubscriberMap.computeIfAbsent(topic,
                t -> datatable.getBooleanTopic(t).subscribe(false)).get();
    }

    /**
     * Gets the boolean value of the given topic. This method will not duplicate the
     * subscriber and can be called repeatedly.
     * 
     * @param topic        The topic assigned in touchboard.
     * @param defaultValue The default value given if none is found
     * @return The boolean value of the given topic.
     */
    public static boolean getBooleanValue(String topic, boolean defaultValue) {
        return BooleanSubscriberMap.computeIfAbsent(topic,
                t -> datatable.getBooleanTopic(t).subscribe(defaultValue)).get();
    }

    // Axis Methods

    /**
     * Runs the given command when the axis is moved. The command will be proxied
     * and run until it is finished, canceled, or moved again.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will run when the axis is moved.
     * @return The trigger for the axis.
     */
    public static Trigger bindAxis(String topic, Command command) {
        return bindAxis(topic, () -> command);
    }

    /**
     * Runs the given command when the axis is moved. The command will be proxied
     * and run until it is finished, canceled, or moved again.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will be proxied to run when the axis is
     *                moved.
     * @return The trigger for the axis.
     */
    public static Trigger bindAxis(String topic, Supplier<Command> command) {
        datatable.getDoubleTopic(topic).publish();

        DoublePublisher feedbackPublisher = datatable.getDoubleTopic("Feedback/" + topic).publish();

        DoubleSubscriber feedbackSubscriber = datatable.getDoubleTopic(topic).subscribe(0);

        DoubleSubscriber dataSubscriber = datatable.getDoubleTopic(topic).subscribe(0,
                PubSubOption.pollStorage(1), PubSubOption.KEEP_DUPLICATES);

        String key = nextBindingKey(topic);

        return bindRestartingTrigger(
                () -> dataSubscriber.readQueueValues().length > 0,
                command,
                () -> true,
                () -> feedbackPublisher.set(feedbackSubscriber.get()),
                "TouchboardProxier: " + key);
    }

    /**
     * Runs the given runnable once when the axis is moved. The runnable will be
     * proxied and run once.
     * 
     * @param topic    The topic assigned in touchboard.
     * @param runnable The runnable that will be proxied to run when the axis is
     *                 moved.
     * @return The trigger for the axis.
     */
    public static Trigger bindAxis(String topic, Runnable runnable) {
        String key = nextBindingKey(topic);

        return bindAxis(topic, Command.noRequirements((coro) -> {
            runnable.run();
        }).named("TouchboardRunnable: " + key));
    }

    // Number Component Methods

    /**
     * Runs the given command when the number component is changed. The command will
     * run until it is finished, canceled, or changed again.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will run when the number component is
     *                changed.
     * @return The trigger for the number component.
     */
    public static Trigger bindNumberComponent(String topic, Command command) {
        return bindNumberComponent(topic, () -> command);
    }

    /**
     * Runs the given command when the number component is changed. The command will
     * be proxied and run until it is finished, canceled, or changed again.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will be proxied to run when the number
     *                component is changed.
     * @return The trigger for the number component.
     */
    public static Trigger bindNumberComponent(String topic, Supplier<Command> command) {
        datatable.getDoubleTopic(topic).publish();

        DoubleSubscriber dataSubscriber = datatable.getDoubleTopic(topic).subscribe(0,
                PubSubOption.pollStorage(1), PubSubOption.KEEP_DUPLICATES);

        String key = nextBindingKey(topic);

        return bindRestartingTrigger(
                () -> dataSubscriber.readQueueValues().length > 0,
                command,
                () -> true,
                null,
                "TouchboardProxier: " + key);
    }

    /**
     * Runs the given runnable once when the number component is changed. The
     * runnable will be proxied and run once.
     * 
     * @param topic    The topic assigned in touchboard.
     * @param runnable The runnable that will be proxied to run when the number
     *                 component is changed.
     * @return The trigger for the number component.
     */
    public static Trigger bindNumberComponent(String topic, Runnable runnable) {
        String key = nextBindingKey(topic);

        return bindNumberComponent(topic, Command.noRequirements((coro) -> {
            runnable.run();
        }).named("TouchboardRunnable: " + key));
    }

    // Array of doubleSubscribers to avoid recreation on every trigger

    private static HashMap<String, DoubleSubscriber> DoubleSubscriberMap = new HashMap<String, DoubleSubscriber>();

    // AXIS + NUMBER COMPONENT value getter

    /**
     * Gets the double value of the given topic. This method will not duplicate the
     * subscriber and can be called repeatedly.
     * 
     * @param topic The topic assigned in touchboard.
     * @return The double value of the given topic.
     */
    public static double getDoubleValue(String topic) {
        return DoubleSubscriberMap.computeIfAbsent(topic,
                t -> datatable.getDoubleTopic(t).subscribe(0.0)).get();
    }

    /**
     * Gets the double value of the given topic. This method will not duplicate the
     * subscriber and can be called repeatedly.
     * 
     * @param topic        The topic assigned in touchboard.
     * @param defaultValue The value that should be used if none is found.
     * 
     * @return The double value of the given topic.
     */
    public static double getDoubleValue(String topic, double defaultValue) {
        return DoubleSubscriberMap.computeIfAbsent(topic,
                t -> datatable.getDoubleTopic(t).subscribe(defaultValue)).get();
    }

    // Dropdown Methods

    /**
     * Runs the given command when the dropdown is changed. The command will be run
     * until it is finished, canceled, or changed again.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will run when the dropdown is changed.
     * @return The trigger for the dropdown.
     */
    public static Trigger bindDropdown(String topic, Command command) {
        return bindDropdown(topic, () -> command);
    }

    /**
     * Runs the given command when the dropdown is changed. The command will be
     * proxied and run until it is finished, canceled, or changed again.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will be proxied to run when the dropdown is
     *                changed.
     * @return The trigger for the dropdown.
     */
    public static Trigger bindDropdown(String topic, Supplier<Command> command) {

        StringSubscriber dataSubscriber = datatable.getStringTopic(topic).subscribe("",
                PubSubOption.pollStorage(2), PubSubOption.KEEP_DUPLICATES);

        String key = nextBindingKey(topic);

        return bindRestartingTrigger(
                () -> dataSubscriber.readQueueValues().length > 0,
                command,
                () -> true,
                null,
                "TouchboardProxier: " + key);
    }

    /**
     * Runs the given runnable once when the dropdown is changed. The runnable will
     * be proxied and run once.
     * 
     * @param topic    The topic assigned in touchboard.
     * @param runnable The runnable that will be proxied to run when the dropdown is
     *                 changed.
     * @return The trigger for the dropdown.
     */
    public static Trigger bindDropdown(String topic, Runnable runnable) {
        String key = nextBindingKey(topic);

        return bindDropdown(topic, Command.noRequirements((coro) -> {
            runnable.run();
        }).named("TouchboardRunnable: " + key));
    }

    // Opt Group Methods

    /**
     * Runs the given command when the opt group is changed. The command will be
     * proxied and run until it is finished, canceled, or changed again.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will be proxied to run when the opt group is
     *                changed.
     * @return The trigger for the opt group.
     */
    public static Trigger bindOptGroup(String topic, Command command) {
        return bindOptGroup(topic, () -> command);
    }

    /**
     * Runs the given command when the opt group is changed. The command will be
     * proxied and run until it is finished, canceled, or changed again.
     * 
     * @param topic   The topic assigned in touchboard.
     * @param command The command that will be proxied to run when the opt group is
     *                changed.
     * @return The trigger for the opt group.
     */
    public static Trigger bindOptGroup(String topic, Supplier<Command> command) {

        StringSubscriber dataSubscriber = datatable.getStringTopic(topic).subscribe("",
                PubSubOption.pollStorage(2), PubSubOption.KEEP_DUPLICATES);

        String key = nextBindingKey(topic);

        return bindRestartingTrigger(
                () -> dataSubscriber.readQueueValues().length > 0,
                command,
                () -> true,
                null,
                "TouchboardProxier: " + key);
    }

    /**
     * Runs the given runnable once when the opt group is changed. The runnable will
     * be proxied and run once.
     * 
     * @param topic    The topic assigned in touchboard.
     * @param runnable The runnable that will be proxied to run when the opt group
     *                 is changed.
     * @return The trigger for the opt group.
     */
    public static Trigger bindOptGroup(String topic, Runnable runnable) {
        String key = nextBindingKey(topic);

        return bindOptGroup(topic, Command.noRequirements((coro) -> {
            runnable.run();
        }).named("TouchboardRunnable: " + key));
    }

    private static HashMap<String, StringSubscriber> StringSubscriberMap = new HashMap<String, StringSubscriber>();

    // OPT GROUP + DROPDOWN COMPONENT value getter

    /**
     * Gets the string value of the given topic. This method will not duplicate the
     * subscriber and can be called repeatedly.
     * 
     * @param topic The topic assigned in touchboard.
     * @return The string value of the given topic.
     */
    public static String getStringValue(String topic) {
        return StringSubscriberMap.computeIfAbsent(topic,
                t -> datatable.getStringTopic(t).subscribe("")).get();
    }

    /**
     * Gets the string value of the given topic. This method will not duplicate the
     * subscriber and can be called repeatedly.
     * 
     * @param topic        The topic assigned in touchboard.
     * @param defaultValue The default value given if none is found.
     * @return The string value of the given topic.
     */
    public static String getStringValue(String topic, String defaultValue) {
        return StringSubscriberMap.computeIfAbsent(topic,
                t -> datatable.getStringTopic(t).subscribe(defaultValue)).get();
    }

    // Helper Methods:
    private static final AtomicInteger commandBindingCounter = new AtomicInteger(0);

    private static String nextBindingKey(String topic) {
        return topic + "#" + commandBindingCounter.incrementAndGet();
    }

    /**
     * Creates a trigger backed by a lowest-priority supervisor coroutine that
     * reacts to every true poll (including consecutive ticks), cancels any
     * previously forked child command, and optionally starts a new command from the
     * supplier.
     *
     * @param hasUpdate       Condition checked on each trigger poll.
     * @param commandSupplier Supplies the command to run when {@code shouldRun} is
     *                        true.
     * @param shouldRun       Whether a new command should be started on this event;
     *                        if false, any active child command is canceled.
     * @param onEvent         Optional callback executed once per event before
     *                        restarting the command (e.g., feedback or reset).
     * @param name            Command name for the supervisor coroutine.
     * @return The bound trigger.
     */
    private static Trigger bindRestartingTrigger(
            BooleanSupplier hasUpdate,
            Supplier<Command> commandSupplier,
            BooleanSupplier shouldRun,
            Runnable onEvent,
            String name) {
        long[] eventVersion = { 0 };
        Trigger trigger = new Trigger(() -> {
            if (hasUpdate.getAsBoolean()) {
                eventVersion[0]++;
                return true;
            }
            return false;
        });

        Command proxy = Command.noRequirements((coro) -> {
            coro.setCancelOnForkFailure(false);
            long seenVersion = -1;
            Command runningChild = null;
            int runningChildRunId = 0;

            while (seenVersion != eventVersion[0]
                    || (runningChild != null && coro.scheduler().runId(runningChild) == runningChildRunId)) {
                if (seenVersion != eventVersion[0]) {
                    seenVersion = eventVersion[0];

                    if (onEvent != null) {
                        onEvent.run();
                    }

                    if (runningChild != null && coro.scheduler().runId(runningChild) == runningChildRunId) {
                        coro.scheduler().cancel(runningChild);
                    }
                    runningChild = null;
                    runningChildRunId = 0;

                    if (shouldRun.getAsBoolean()) {
                        Command next = commandSupplier.get();
                        if (next != null) {
                            Coroutine.ForkResult result = coro.fork(next);
                            if (result.successful() && !result.getForkedCommands().isEmpty()) {
                                Scheduler.ScheduleResult.Successful forked = result.getForkedCommands().get(0);
                                if (forked instanceof Scheduler.ScheduleResult.Success
                                        && coro.scheduler().runId(forked.command()) == forked.runId()) {
                                    runningChild = forked.command();
                                    runningChildRunId = forked.runId();
                                }
                            }
                        }
                    }
                }

                if (runningChild != null && coro.scheduler().runId(runningChild) == runningChildRunId) {
                    coro.yield();
                }
            }
        }).withPriority(Command.LOWEST_PRIORITY).named(name);

        return trigger.ifTrue(proxy);
    }

}
