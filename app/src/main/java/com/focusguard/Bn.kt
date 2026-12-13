package com.focusguard

/** Lightweight Bangla layer: exact phrases first, then fragments for dynamic text, then Bengali digits. */
object Bn {
    private val exact = mapOf(
        "Home" to "হোম", "Block" to "ব্লক", "Stats" to "পরিসংখ্যান", "Settings" to "সেটিংস",
        "Full Lock" to "ফুল লক", "App Block" to "অ্যাপ ব্লক", "LOCK DURATION" to "লকের সময়", "hours" to "ঘণ্টা", "minutes" to "মিনিট",
        "+ Add reason (optional)" to "+ কারণ লিখুন (ঐচ্ছিক)", "Why am I locking? (e.g. Finish thesis)" to "কেন লক করছি? (যেমন: থিসিস শেষ করা)",
        "Start Full Lock" to "ফুল লক শুরু করুন", "Start App Block" to "অ্যাপ ব্লক শুরু করুন", "Schedules" to "শিডিউল",
        "No schedule yet · tap to add" to "কোনো শিডিউল নেই · যোগ করতে ট্যাপ করুন",
        "Enable the Accessibility service in Settings to start." to "শুরু করতে সেটিংসে Accessibility চালু করুন।",
        "Pick at least one app to block in the Block tab." to "ব্লক ট্যাবে অন্তত একটি অ্যাপ বাছুন।",
        "Block Rules" to "ব্লক নিয়ম", "+ Apps" to "+ অ্যাপ", "Deep Work" to "ডিপ ওয়ার্ক", "Social Detox" to "সোশ্যাল ডিটক্স", "Sleep Mode" to "স্লিপ মোড",
        "Essential Lock Whitelist" to "লকের সময় অনুমোদিত অ্যাপ", "Manage" to "পরিবর্তন", "None selected" to "কিছু বাছা হয়নি",
        "Lock settings during session" to "সেশনের সময় সেটিংস লক", "Blocks Settings and installer while a session runs" to "সেশন চলাকালে সেটিংস ও ইনস্টলার বন্ধ থাকবে",
        "Done" to "সম্পন্ন", "Apps" to "অ্যাপ", "Search apps..." to "অ্যাপ খুঁজুন...", "Focus Stats" to "ফোকাস পরিসংখ্যান", "Last 7 days" to "গত ৭ দিন",
        "LOCKED THIS WEEK" to "এই সপ্তাহে লক", "TIME RECLAIMED" to "ফিরে পাওয়া সময়", "Daily focus" to "দৈনিক ফোকাস", "This month" to "এই মাস",
        "Daily average (7d)" to "দৈনিক গড় (৭ দিন)", "Pickups today" to "আজ ফোন তোলা", "Top distraction" to "সবচেয়ে বড় বিক্ষেপ",
        "Collecting your baseline…" to "আপনার তুলনার ভিত্তি তৈরি হচ্ছে…", "Comes after a couple of days of use." to "কয়েক দিন ব্যবহারের পর দেখা যাবে।",
        "Allow Usage Access to see screen time, pickups and reclaimed time." to "স্ক্রিন টাইম, পিকআপ ও ফিরে পাওয়া সময় দেখতে Usage Access দিন।",
        "Open Usage Access settings" to "Usage Access সেটিংস খুলুন",
        "PERMISSION HEALTH" to "পারমিশন অবস্থা", "LOCK BEHAVIOR" to "লকের আচরণ", "WELLNESS & LANGUAGE" to "সুস্থতা ও ভাষা",
        "Granted" to "দেওয়া আছে", "Allow" to "অনুমতি দিন", "All set" to "সব ঠিক আছে",
        "Accessibility Service" to "Accessibility সার্ভিস", "Usage Access" to "Usage Access", "Notifications" to "নোটিফিকেশন", "Exact alarms" to "এক্সাক্ট অ্যালার্ম",
        "Battery & OEM autostart" to "ব্যাটারি ও অটোস্টার্ট", "Do Not Disturb access" to "ডু নট ডিস্টার্ব অ্যাক্সেস", "Device admin" to "ডিভাইস অ্যাডমিন",
        "Do Not Disturb during lock" to "লকের সময় ডু নট ডিস্টার্ব", "Prevent uninstall during lock" to "লকের সময় আনইনস্টল ঠেকান",
        "20-20-20 Eye reminder" to "২০-২০-২০ চোখের বিশ্রাম", "Every 20 minutes: look 20 ft away for 20 seconds" to "প্রতি ২০ মিনিটে ২০ ফুট দূরে ২০ সেকেন্ড তাকান",
        "Accidental lock?" to "ভুল করে লক করেছেন?", "Hold 2s for Emergency Exit" to "জরুরি বের হতে ২ সেকেন্ড ধরে রাখুন",
        "Hold 2s to Request Override" to "ওভাররাইড চাইতে ২ সেকেন্ড ধরে রাখুন", "Override only · Resets Mon" to "শুধু ওভাররাইড · সোমবার রিসেট",
        "End lock now?" to "এখনই লক শেষ করবেন?", "This uses your weekly emergency exit." to "এতে সাপ্তাহিক জরুরি এক্সিট খরচ হবে।",
        "Keep going" to "চালিয়ে যান", "End lock now" to "এখনই শেষ করুন", "Remember why you locked" to "মনে করুন কেন লক করেছিলেন",
        "Stay focused." to "মনোযোগ ধরে রাখুন।", "Type this code to unlock" to "আনলক করতে এই কোড লিখুন",
        "REMAINING" to "বাকি", "Incoming calls allowed" to "ইনকামিং কল চলবে", "ALLOWED DURING LOCK" to "লকের সময় অনুমোদিত",
        "Back to Home" to "হোমে ফিরুন", "Cancel" to "বাতিল", "Save" to "সংরক্ষণ", "Duplicate" to "কপি", "Delete" to "মুছুন",
        "+ Add schedule" to "+ শিডিউল যোগ করুন", "No schedules yet" to "এখনও কোনো শিডিউল নেই",
        "Rule: in any 24 hours, at least 2 hours stay unlocked." to "নিয়ম: যেকোনো ২৪ ঘণ্টায় অন্তত ২ ঘণ্টা আনলক থাকবে।",
        "Cancel change" to "পরিবর্তন বাতিল", "START TIME" to "শুরুর সময়", "New schedule" to "নতুন শিডিউল", "Edit schedule" to "শিডিউল সম্পাদনা",
        "Name" to "নাম", "Reason (optional)" to "কারণ (ঐচ্ছিক)", "Sleep" to "ঘুম", "Work" to "কাজ", "Study" to "পড়াশোনা",
        "How FocusGuard works" to "FocusGuard কীভাবে কাজ করে", "Permissions" to "পারমিশন", "Safety check" to "নিরাপত্তা যাচাই",
        "Allow Accessibility" to "Accessibility চালু করুন", "Allow battery exemption" to "ব্যাটারি ছাড় দিন", "Next" to "পরবর্তী",
        "Start using FocusGuard" to "FocusGuard ব্যবহার শুরু করুন", "Session complete" to "সেশন সম্পন্ন", "Session ended" to "সেশন শেষ",
        "An emergency exit or override was used." to "জরুরি এক্সিট বা ওভাররাইড ব্যবহার হয়েছে।",
        "Accessibility is off. Turn it back on or blocking stops." to "Accessibility বন্ধ। আবার চালু না করলে ব্লকিং থামবে।", "Turn on" to "চালু করুন",
        "Accessibility access" to "Accessibility অ্যাক্সেস", "Agree & open settings" to "সম্মত ও সেটিংস খুলুন",
        "Override request" to "ওভাররাইড অনুরোধ", "Language" to "ভাষা"
    )
    private val frags = listOf(
        "Unlocks at " to "আনলক হবে ", "Next: " to "পরবর্তী: ", " is blocked" to " ব্লক করা আছে", "until " to "পর্যন্ত ",
        " action needed" to "টি কাজ বাকি", "d streak" to " দিনের স্ট্রিক", "Emergency exits: " to "জরুরি এক্সিট: ",
        " exit left this week · Resets Mon" to "টি এক্সিট বাকি এই সপ্তাহে · সোমবার রিসেট", " left · Resets Mon" to " বাকি · সোমবার রিসেট",
        "Undo Lock (" to "লক বাতিল (", "Focused for " to "ফোকাস করেছেন ", "Streak: " to "স্ট্রিক: ", " days" to " দিন", "/day" to "/দিন",
        "Emergency Call (" to "জরুরি কল (", "Change in " to "পরিবর্তন কার্যকর: ", "Turning off in " to "বন্ধ হবে ", "STEP " to "ধাপ ", " OF " to " / ",
        "Blocks the entire phone except " to "পুরো ফোন ব্লক, শুধু ", " whitelisted apps" to "টি অনুমোদিত অ্যাপ বাদে", "Blocks " to "ব্লক হবে: ", " apps only" to " অ্যাপ শুধু",
        "FULL LOCK" to "ফুল লক", "APP BLOCK" to "অ্যাপ ব্লক", "screen time vs baseline" to "স্ক্রিন টাইম (আগের তুলনায়)", "Whitelist during lock: " to "লকের সময় অনুমোদিত: ",
        "Emergency calling (" to "জরুরি কলিং ("
    ).sortedByDescending { it.first.length }

    fun tr(s: String): String {
        exact[s]?.let { return digits(it) }
        var r = s
        for ((a, b) in frags) r = r.replace(a, b)
        return digits(r)
    }
    private fun digits(s: String): String = s.map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("")
}
