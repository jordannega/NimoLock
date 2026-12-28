package com.example.util

import androidx.compose.runtime.Immutable

@Immutable
data class MotivationQuote(
    val text: String,
    val tag: String,
)

/**
 * Large curated deck of 90 distinct anti-distraction & discipline quotes so the user
 * gets fresh perspective every single day and on every blocked app launch.
 */
object MotivationQuotes {
    val all: List<MotivationQuote> = listOf(
        // Anti-Scroll & Attention
        MotivationQuote("Every minute you trade to the feed is a vote for the person you used to be.", "FOCUS"),
        MotivationQuote("You didn't miss anything in the last hour. You're not missing anything right now.", "ANTI-SCROLL"),
        MotivationQuote("The algorithm was built by thousands of engineers to steal what you're trying to protect.", "FOCUS"),
        MotivationQuote("Boredom is the doorway to original thinking. Don't slam it shut with scrolling.", "CLARITY"),
        MotivationQuote("If it isn't serving your future, it's renting your present for free.", "TIME"),
        MotivationQuote("Nobody ever finished an endless feed and felt proud of themselves.", "ANTI-SCROLL"),
        MotivationQuote("A five-second impulse shouldn't rewrite a five-hour promise.", "DISCIPLINE"),
        MotivationQuote("Silence feels uncomfortable right before it becomes your superpower.", "CLARITY"),
        MotivationQuote("Don't trade a real life for someone else's highlight reel.", "PERSPECTIVE"),
        MotivationQuote("Your attention is the rarest currency you own. Stop handing it out to strangers.", "FOCUS"),
        MotivationQuote("When you close the app, you open the day.", "ACTION"),
        MotivationQuote("Rest looks like quiet, movement, or sleep — not two hours of flickering glass.", "CLARITY"),
        MotivationQuote("The urge peaks in ninety seconds. Let it pass without negotiating.", "CONTROL"),
        MotivationQuote("Scrolling numbs stress; finishing work removes it.", "MOMENTUM"),
        MotivationQuote("You picked up the phone to escape a hard task, not because you needed to check anything.", "HONESTY"),

        // Discipline & Self-Mastery
        MotivationQuote("Self-respect is built in the quiet moments when you tell yourself no and mean it.", "DISCIPLINE"),
        MotivationQuote("You locked this app because a clearer version of you knew you needed the guardrails.", "PROMISE"),
        MotivationQuote("Discipline isn't punishment — it's choosing what you want most over what you want right now.", "DISCIPLINE"),
        MotivationQuote("Keep the promises you make to yourself when nobody is watching.", "INTEGRITY"),
        MotivationQuote("The locked door isn't trapping you. It's protecting your freedom to focus.", "FREEDOM"),
        MotivationQuote("Comfort is loud in the moment and completely silent when results are counted.", "DISCIPLINE"),
        MotivationQuote("Strong habits aren't built when you feel motivated; they're built when you resist the shortcut.", "HABIT"),
        MotivationQuote("Every time you walk away from a blocked app, your willpower gets heavier.", "STRENGTH"),
        MotivationQuote("You don't need more willpower — you just need to honor the lock you already set.", "COMMITMENT"),
        MotivationQuote("Small acts of restraint compound faster than bursts of motivation ever will.", "HABIT"),
        MotivationQuote("Be harder to distract than the world is loud.", "FOCUS"),
        MotivationQuote("Respect the timer. It's the voice of your future self speaking right now.", "PROMISE"),
        MotivationQuote("Real freedom is being able to leave your phone face down for five hours straight.", "FREEDOM"),
        MotivationQuote("Control the urge today so the urge doesn't control your decade.", "CONTROL"),
        MotivationQuote("The version of you that wakes up tomorrow will thank you for holding the line.", "PRIDE"),

        // Time & Urgency
        MotivationQuote("Hours slip away in silence and never send an invoice until the year is over.", "TIME"),
        MotivationQuote("This exact afternoon will never come back. Spend it on something worth remembering.", "TIME"),
        MotivationQuote("Five focused hours can finish what five distracted days never touch.", "MOMENTUM"),
        MotivationQuote("You always have time for the life you want — once you stop donating it to notifications.", "TIME"),
        MotivationQuote("Time passes whether you lock in or drift off. Decide which outcome you'll wear tonight.", "CHOICE"),
        MotivationQuote("Protect the next sixty minutes as if your biggest goal depends on them.", "FOCUS"),
        MotivationQuote("An hour of deep work buys back a week of low-grade guilt.", "MOMENTUM"),
        MotivationQuote("Don't count the minutes left on the lock — make the minutes count while it's sealed.", "ACTION"),
        MotivationQuote("The clock is already moving. Let it move you forward instead of sideways.", "TIME"),
        MotivationQuote("Tonight, you'll be proud of what you built or frustrated by what you refreshed.", "CHOICE"),
        MotivationQuote("You can always scroll later. You can rarely get this window of momentum back.", "TIME"),
        MotivationQuote("One unbroken afternoon beats twenty scattered check-ins.", "FOCUS"),
        MotivationQuote("Your calendar reveals your priorities louder than your intentions ever could.", "HONESTY"),
        MotivationQuote("Don't spend tomorrow apologizing for how you spent today.", "PRIDE"),
        MotivationQuote("Guard your morning like a fortress; guard your evening like a sanctuary.", "HABIT"),

        // Momentum & Action
        MotivationQuote("Close this screen and do the single next step you've been postponing.", "ACTION"),
        MotivationQuote("Start ugly, start small, just start before the restlessness wins.", "MOMENTUM"),
        MotivationQuote("Motion cures anxiety faster than refreshing ever has.", "ACTION"),
        MotivationQuote("One completed page beats ten planned chapters.", "MOMENTUM"),
        MotivationQuote("Put the phone down, drop your shoulders, take one deep breath, and begin.", "PRESENCE"),
        MotivationQuote("Action turns dread into clarity in less than ten minutes.", "ACTION"),
        MotivationQuote("Your real project is waiting in the physical world right past this glass.", "FOCUS"),
        MotivationQuote("Every time you choose the work over the loop, you tilt the scoreboard your way.", "STRENGTH"),
        MotivationQuote("Progress is quiet, slightly boring, and deeply satisfying at the end of the day.", "MOMENTUM"),
        MotivationQuote("You don't need the whole mountain tonight — just the next clean step.", "ACTION"),
        MotivationQuote("Make something today that you couldn't make while checking a screen every four minutes.", "CRAFT"),
        MotivationQuote("Great work demands long stretches of unglamorous silence.", "CRAFT"),
        MotivationQuote("Do the hard thing first and watch how light the rest of the day feels.", "ACTION"),
        MotivationQuote("Momentum loves a clean environment and an unbroken hour.", "MOMENTUM"),
        MotivationQuote("Walk away from the screen right now and reclaim your pace.", "CONTROL"),

        // Regret vs. Pride
        MotivationQuote("You have never once regretted finishing a session you committed to.", "PRIDE"),
        MotivationQuote("Relief from quitting lasts thirty seconds; pride from finishing lasts all week.", "PRIDE"),
        MotivationQuote("Future-you is watching this exact second. Make it easy to respect you.", "COMMITMENT"),
        MotivationQuote("Choose the slight discomfort of staying locked over the heavy regret of giving in.", "CHOICE"),
        MotivationQuote("A broken promise to yourself feels tiny at first and expensive later.", "INTEGRITY"),
        MotivationQuote("There is nothing inside that app worth breaking your streak for.", "HONESTY"),
        MotivationQuote("Stand tall when the lock opens — knowing you didn't cheat a single second.", "PRIDE"),
        MotivationQuote("Earn the break by actually living the focus block.", "DISCIPLINE"),
        MotivationQuote("The craving asks for five minutes and always takes two hours.", "HONESTY"),
        MotivationQuote("You are stronger than a reflexive tap.", "STRENGTH"),
        MotivationQuote("Hold the standard. Especially when it feels inconvenient.", "INTEGRITY"),
        MotivationQuote("No shortcut builds confidence. Keeping the lock does.", "PRIDE"),
        MotivationQuote("Win this hour quietly and let your results do the talking.", "STRENGTH"),
        MotivationQuote("The urge is temporary. The person you become by ignoring it stays.", "GROWTH"),
        MotivationQuote("Every lock you survive rewires what you believe you can resist.", "GROWTH"),

        // Presence & Stoic Clarity
        MotivationQuote("Look up. There is an entire life happening around you in real resolution.", "PRESENCE"),
        MotivationQuote("Calm minds finish faster than frantic ones.", "CLARITY"),
        MotivationQuote("Nothing urgent lives inside a social feed.", "ANTI-SCROLL"),
        MotivationQuote("Drink water, stretch your neck, and give your eyes something farther than twelve inches away.", "PRESENCE"),
        MotivationQuote("A peaceful brain needs fewer inputs, not better feeds.", "CLARITY"),
        MotivationQuote("You don't owe instant access to anyone's opinion today.", "PEACE"),
        MotivationQuote("Protect your peace like it's expensive — because it is.", "PEACE"),
        MotivationQuote("Notice the reflex to check. Smile at it. Leave it alone.", "CONTROL"),
        MotivationQuote("Depth is a competitive advantage in a distracted world.", "CRAFT"),
        MotivationQuote("Real joy comes from building, learning, moving, and connecting — not passively consuming.", "PRESENCE"),
        MotivationQuote("Let your mind breathe for a few uninterrupted hours.", "CLARITY"),
        MotivationQuote("One focused human beats a hundred fragmented ones.", "FOCUS"),
        MotivationQuote("What you repeatedly ignore shapes your mind as much as what you study.", "GROWTH"),
        MotivationQuote("Leave the digital noise outside the door. Step back into your own head.", "PEACE"),
        MotivationQuote("Locked apps. Open mind. Go make today count.", "NimoLock"),
    )

    fun byIndex(index: Int): MotivationQuote {
        val safe = ((index % all.size) + all.size) % all.size
        return all[safe]
    }
}
