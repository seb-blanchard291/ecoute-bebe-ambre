# Privacy Policy

Ambre Baby Monitor does not collect or transmit any personal information. All settings (PIN hash, approved numbers, toggles) are stored locally on the device, in the app's private storage.

We require the following permissions:

`READ_PHONE_STATE`: This permission is required to detect incoming calls.
`READ_CALL_LOG`: Since Android 10, the calling number is only delivered to apps holding this permission. It is required for the approved-numbers and contacts filtering. The call log itself is never read or stored.
`ANSWER_PHONE_CALLS`: This permission is required to automatically answer an incoming phone call.
`READ_CONTACTS`: Optional. Only requested when you use the contacts-based filtering modes or add a number from the contacts picker. The contacts are only read locally, on the device.
`RECEIVE_SMS`: This permission is required to receive the SMS commands (PIN + command).
`SEND_SMS`: This permission is required to reply to the SMS commands (HELP, LIST, STATUS, confirmations).
`MODIFY_AUDIO_SETTINGS`: This permission is required to turn the speakerphone on and off during a call.
