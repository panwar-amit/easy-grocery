# Groczy Delivery Slots

The customer picks a day and a time window for the delivery. Each window takes only so many orders on a day.

This extension has the rules and the services, and no windows. The windows of the sample delivery come from [groczyslottimes](../groczyslottimes/README.md).

## Windows

One `GroczySlotWindow` for each time of the day and delivery mode. Change them with ImpEx. A change works at once.

| Field | Meaning |
|---|---|
| `code` | Its name in orders and services |
| `deliveryMode` | The code of the delivery mode, such as `groczy-standard` |
| `startTime`, `endTime` | Such as `07:00` and `10:00` |
| `firstDay`, `lastDay` | Which days can be chosen, counted from today: `1` is tomorrow |
| `closesHoursBefore` | Nobody can choose it later than this |
| `capacity` | So many orders on each day |
| `active` | `false` takes it out of the offer. Orders keep it |

```
UPDATE GroczySlotWindow; code[unique = true]     ; capacity
                       ; groczy-standard-morning ; 30
```

**A delivery mode without an active window needs no choice.** So other stores in the same SAP Commerce are not touched, and to switch the slots off, set all windows to `active = false`.

A window with a typing error is left out, and the log names it. Holidays and weekdays are not there yet: a window is offered on every day.

## How a place is counted

1. A chosen window is held for the cart for 30 minutes. A second choice gives the first one back.
2. Before SAP Commerce asks for the payment, it checks the window again. If the 30 minutes are over, it takes the place again if one is left. If not, the order is refused and nothing is paid.
3. The order keeps the place. A cancelled order gives it back.

Two customers can never get the same last place, also with several servers: only one at a time can take a place in a window.

> Whoever places orders has to choose a window first, also an app or an assistant. Those that do not know this service are refused with the reason `groczySlotMissing`. A payment service that charges **before** it places the order must ask for the offer first: it can only be told afterwards.

## Services

| Address | |
|---|---|
| `GET /occ/v2/{site}/users/{user}/carts/{cart}/easy/delivery-slots` | The windows for the delivery mode of the cart, and `selected` |
| `PUT` to the same address, with `{"code": "groczy-standard-morning", "day": "2027-01-31"}` | Holds a window. `result` is `held`, `full` or `closed`, together with the windows of this moment |
| `GET /occ/v2/{site}/users/{user}/orders/{order}/easy/delivery-slot` | The window of an order. Empty for an order from before |

An order that is refused has the reason `groczySlotMissing` or `groczySlotGone` in its error.

The storefront shows all of it with the library [groczy-slots](https://github.com/panwar-amit/spartacus-libraries/tree/main/projects/groczy-slots). **Install the library before the windows**, or customers cannot order.

## Settings

| Property | Default |
|---|---|
| `groczyslots.timeZone` | `Asia/Kolkata`. "Tomorrow" starts at midnight there |
| `groczyslots.holdMinutes` | `30` |

A booking knows its cart and its order, and nothing about the customer. Carts that nobody came back to are removed after a day, when somebody chooses the same window.

The two classes in `gensrc` are written by `python3 tools/generate_models.py groczyslots` from `easytypes.json`.

**Uninstall:** nobody has to choose a time any more. Windows and bookings stay in the database, because open orders need them.
