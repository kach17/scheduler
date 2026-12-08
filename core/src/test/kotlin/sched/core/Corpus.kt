package sched.core

import java.time.LocalDateTime

/**
 * Every sentence we have met, with how it must parse (see [brief]). Today is Monday 7 Dec 2026, 08:00.
 * Add a line whenever a sentence is fixed or a new one is supported; a change that breaks a line is wrong, not the line.
 * [GAPS] lists what is known not to work yet, so it is a to-do list and not a surprise.
 */
internal val CORPUS_NOW: LocalDateTime = LocalDateTime.of(2026, 12, 7, 8, 0)

internal val CORPUS = """
can you mark Judo every Tuesday and Wednesday at 7:15PM for one and half hour => appt|Judo|19:15|90m|every 1 weekly tue+wed
can you please call mom tomorrow at 5pm => task|Call mom|12-08 17:00|due ||
call mom please => task|Call mom||due ||
set a reminder to call mom at 5pm => remind|Call mom|17:00|
set a reminder for 5pm to call mom => remind|Call mom|17:00|
set a reminder for tomorrow at 9 to submit the form => remind|Submit the form|12-08 09:00|
set a reminder call mom tomorrow => remind|Call mom|12-08|
reminder to pay rent on Friday => remind|Pay rent|12-11|
remind me to call mom at 5pm => remind|Call mom|17:00|
don't let me forget to take the trash out tonight => remind|Take the trash out|12-07 20:00|
I need to fill that form by tuesday => task|Fill that form||due 12-08||
I have to submit the report by Friday at 5 => task|Submit the report||due 12-11 17:00||
the form is due Saturday => task|The form||due 12-12||
it's due on Saturday => task|||due 12-12||
fill the form due Saturday => task|Fill the form||due 12-12||
tax return due on the 15th => task|Tax return||due 12-15||
the report is due Monday at noon => task|The report||due 12-14 12:00||
deadline for the report is Monday => task|The report||due 12-14||
I should really email John by end of day => task|Email John||due 12-07||
get the form done by Tuesday => task|The form||due 12-08||
I need to finish the report => task|Finish the report||due ||
finish the report => done|the report
finish the slides before the meeting => task|Finish the slides before the meeting||due ||
I'll call mom at 5 => task|Call mom|17:00|due ||
what is the capital of france => unknown
should i call mom => unknown
every other Tuesday at 7pm judo => task|Judo|19:00|due ||every 2 weekly tue
rename dentist to orthodontist => unknown
snooze that => unknown
no, Thursday => unknown
set a timer for 10 minutes => unknown
extend the meeting by 15 minutes => unknown
stop the judo series => unknown
how long is the meeting => unknown
yes => unknown
undo => unknown
what's on tomorrow => query|schedule
meeting 2 to 3pm tomorrow => appt|Meeting|12-08 14:00|60m|
from 9 to 5 work on the report => task|Work on the report|09:00|due |480m|
lunch with anna between 12 and 1pm => task|Lunch with anna|12:00|due |60m|
dinner at 7 => task|Dinner|19:00|due ||
wake me up at 6 => task|Wake me up|06:00|due ||
call mom tomorrow morning => task|Call mom|12-08|due ||
remind me tomorrow morning to take pills => remind|Take pills|12-08 09:00|
remind me tonight to lock the door => remind|Lock the door|12-07 20:00|
dentist tomorrow afternoon => task|Dentist|12-08|due ||
dentist appointment tomorrow afternoon => appt|Dentist appointment|12-08 14:00||
take vitamins every morning => task|Take vitamins|09:00|due ||every 1 daily
call mom on the fifteenth => task|Call mom|12-15|due ||
tax return due on the fifteenth => task|Tax return||due 12-15||
dentist on december twenty first at 3pm => task|Dentist|12-21 15:00|due ||
pay rent on the 20th => task|Pay rent|12-20|due ||
skip judo this week => skip|judo|
skip judo tomorrow => skip|judo|12-08
skip the gym today => skip|gym|12-07
skip => skip||
push the meeting back by 30 minutes => shift|the meeting|30
push the meeting back 30 minutes => shift|the meeting|30
delay the dentist by an hour => shift|the dentist|60
move the standup 15 minutes later => shift|the standup|15
move the standup 15 minutes earlier => shift|the standup|-15
pull the meeting forward by half an hour => shift|the meeting|-30
move the meeting to 5pm => move|the meeting|17:00
seven fifteen pm call mom => task|Call mom|19:15|due ||
gym at 7 15 pm for an hour and a half => task|Gym|19:15|due |90m|
call mom at 5 for a quarter of an hour => task|Call mom|17:00|due |15m|
workout for one and a half hours tomorrow at 6pm => task|Workout|12-08 18:00|due |90m|
Judo every Tuesday and Wednesday at 7:15pm => task|Judo|19:15|due ||every 1 weekly tue+wed
Judo every Tuesday at 7:15pm for 90 minutes => task|Judo|19:15|due |90m|every 1 weekly tue
add judo tuesdays and thursdays 7 15 pm => task|Judo|19:15|due ||every 1 weekly tue+thu
schedule dentist tomorrow at 3pm => appt|Dentist|12-08 15:00||
dentist tomorrow 3 pm for an hour => task|Dentist|12-08 15:00|due |60m|
book a meeting with Sam next Friday at 10 => appt|Meeting with Sam|12-18 10:00||
lunch with mom on the 15th at noon => task|Lunch with mom|12-15 12:00|due ||
call mom at 4pm => task|Call mom|16:00|due ||
call mom => task|Call mom||due ||
remind me to take pills every day at 8am => remind|Take pills|08:00|every 1 daily
remind me in 20 minutes to check the oven => remind|Check the oven|12-07 08:20|
remind me in half an hour to call mom => remind|Call mom|12-07 08:30|
remind me tomorrow morning to buy milk => remind|Buy milk|12-08 09:00|
buy milk by Friday => task|Buy milk||due 12-11||
finish report by Friday 5pm for 2 hours => task|Finish report||due 12-11 17:00|120m|
gym every weekday at 6:30am => task|Gym|06:30|due ||every 1 weekly mon+tue+wed+thu+fri
water plants every 3 days at 9am => task|Water plants|09:00|due ||every 3 daily
move dentist to Thursday at 2pm => move|dentist|12-10 14:00
push dentist back by an hour => shift|dentist|60
cancel the dentist => cancel|the dentist
I'm done with the report => done|the report
mark report as done => done|report
what do I have on Friday => query|schedule
what's next => query|next
can you please add a haircut next Monday at 11am => task|Haircut|12-14 11:00|due ||
put gym on my calendar for 5pm today => task|Gym|12-07 17:00|due ||
I need to call the bank this afternoon => task|Call the bank||due ||
tonight at 8 movie with Anna => task|Movie with Anna|12-07 20:00|due ||
standup every weekday at 9:30 for 15 minutes => task|Standup|09:30|due |15m|every 1 weekly mon+tue+wed+thu+fri
meeting from 2 to 3pm tomorrow => appt|Meeting|12-08 14:00|60m|
meeting 2pm to 3:30pm on Thursday => appt|Meeting|12-10 14:00|90m|
dinner at half past seven => task|Dinner|19:30|due ||
lunch at quarter to one tomorrow => task|Lunch|12-08 12:45|due ||
wake me up at 6:45 => task|Wake me up|06:45|due ||
morning run 6am for 45 minutes every Monday Wednesday Friday => task|Run|06:00|due |45m|every 1 weekly mon+wed+fri
doctor on December 20th at 10:30 => task|Doctor|12-20 10:30|due ||
doctor on the 20th at 10:30 am => task|Doctor|12-20 10:30|due ||
tomorrow at 9 am yoga => task|Yoga|12-08 09:00|due ||
at 5 pm call the plumber => task|Call the plumber|17:00|due ||
Judo every Tuesday and Wednesday at 7:15 p.m. for an hour and a half => task|Judo|19:15|due |90m|every 1 weekly tue+wed
Judo every Tuesday and Wednesday at seven fifteen pm for ninety minutes => task|Judo|19:15|due |90m|every 1 weekly tue+wed
Judo every Tuesday and Wednesday at 7:15 PM for 1.5 hours => task|Judo|19:15|due |90m|every 1 weekly tue+wed
Judo every Tuesday and Wednesday at 7:15 PM for one and a half hours => task|Judo|19:15|due |90m|every 1 weekly tue+wed
Judo every Tuesday and Wednesday at 7:15 PM for two hours => task|Judo|19:15|due |120m|every 1 weekly tue+wed
delete judo => cancel|judo
when is my dentist => unknown
when is judo => unknown
am I free tomorrow at 3 => query|schedule
am I free on Friday afternoon => query|schedule
what's my day look like => unknown
what's on this week => query|schedule
what's left today => query|schedule
what tasks do I have => query|pending_tasks
how long until my next meeting => unknown
change dentist to 4pm => move|dentist|16:00
in 2 hours call the plumber => task|Call the plumber|12-07 10:00|due ||
in two hours call the plumber => task|Call the plumber|12-07 10:00|due ||
the day after tomorrow at 5 dentist => task|The dentist|12-09 17:00|due ||
Saturday morning farmer's market => task|Farmer's market|12-12|due ||
dentist Monday => task|Dentist|12-14|due ||
dentist Monday at 3 => task|Dentist|12-14 15:00|due ||
Monday at 3pm => task||12-14 15:00|due ||
3pm => task||15:00|due ||
7:15 => task||07:15|due ||
no => unknown
add milk to my list => task|Milk||due ||
I have to email John today => task|Email John|12-07|due ||
email John by tomorrow evening => task|Email John||due 12-08||
reschedule judo to 8pm => move|judo|20:00
move judo to 8pm tomorrow only => move|judo|12-08 20:00
cancel judo on Wednesday => cancel|judo on wednesday
cancel today's judo => cancel|today's judo
remind me to call mom => remind|Call mom||
remind me about the dentist tomorrow => remind|Dentist|12-08|
I need to fill out the form by tuesday => task|Fill out the form||due 12-08||
submit taxes before Friday => task|Submit taxes||due 12-11||
need to buy a gift before Saturday => task|Buy a gift||due 12-12||
its due saturday => task|||due 12-12||
I need to get the form done by friday => task|The form||due 12-11||
alarm at 6:30 tomorrow => task|Alarm|12-08 06:30|due ||
gym tomorrow evening => task|Gym|12-08|due ||
"""

/** Sentences that parse wrongly or not at all today. Not asserted; promote one to [CORPUS] when it is fixed. */
internal val GAPS = mapOf(
    "pay rent on the 1st of every month at 9" to "day of month ignored; 'on the 1st' stays in the title",
    "cancel all meetings tomorrow" to "bulk cancel is not understood",
    "the meeting got moved to 4" to "a statement, not a command: becomes an appointment without a time",
    "twice a week gym" to "'twice a week' not understood",
    "first Monday of every month at 10 team sync" to "'first Monday of the month' not understood",
    "judo every Tuesday at 7pm until January" to "end of a series not understood",
    "judo every Tuesday at 7pm for the next 4 weeks" to "end of a series not understood",
    "remind me 10 minutes before the dentist" to "reminders relative to another item are not understood",
    "remind me an hour before judo" to "reminders relative to another item are not understood",
    "remind me 10 minutes before the meeting" to "reminders relative to another item are not understood",
    "make dentist 45 minutes" to "changing the length of an existing item is not understood",
    "next month on the 3rd pay rent" to "'next month' stays in the title",
    "call mom twice a week" to "'twice a week' not understood",
    "move my dentist appointment to next week" to "moves to the Monday of next week, not 'some day next week'",
)
