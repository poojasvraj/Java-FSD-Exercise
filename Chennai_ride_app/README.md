# Chennai Ride App - OOPs Assignment

The core business engine of a bike, auto and cab ride-hailing app for Chennai, in plain **Java 17**.
No database, no web server, no framework, no external jars: everything lives in memory and is driven
from `main()`.

`ChennaiRideApp.main()` simulates one working day (8:30 AM to 11:43 PM) covering all 12 scenarios from
the handout, and `SelfCheck` runs 59 automated checks, including the three worked examples.

## How to run

You need JDK 17 or newer (`java -version`).

**Windows** (Command Prompt or PowerShell, from this folder):

```bat
build.bat
```

**macOS / Linux:**

```bash
./build.sh
```

Both scripts compile with `javac --release 17`, run the simulated day and the self-check, save the
combined output in `output.txt` and print it. The exit code is non-zero if any check fails.

To run the two programs by hand:

```bash
javac --release 17 -encoding UTF-8 -d out -sourcepath src src/com/ridehailing/app/ChennaiRideApp.java src/com/ridehailing/check/SelfCheck.java
java -cp out com.ridehailing.app.ChennaiRideApp
java -cp out com.ridehailing.check.SelfCheck
```

Every run prints exactly the same output: time comes from `SimulatedClock` (never the system clock),
and OTPs and UPI references come from seeded `java.util.Random` objects.

On Windows the scripts switch the console to UTF-8 (`chcp 65001`) so the `₹` sign prints correctly.

## Package structure

```text
Chennai_ride_app/
├── build.sh / build.bat          compile with javac --release 17 and run
├── output.txt                    console output of main() and SelfCheck
├── README.md
└── src/com/ridehailing/
    ├── app/            ChennaiRideApp (main), ChennaiWorld (wiring + seed data)
    ├── model/common/   Money, Location, ServiceArea, ChennaiPlaces, PlatformRules
    ├── model/user/     User, Customer, Captain, CaptainStatus
    ├── model/vehicle/  Vehicle, Bike, Auto, Cab, CabEconomy, CabPremium, VehicleType
    ├── model/ride/     Ride, RideRequest, RideStatus, FareEstimate, FareReceipt,
    │                   OutstandingFee, CancellationReason, TimelineEntry
    ├── model/payment/  Payable, OneTimePayment, UpiPayment, CashPayment, WalletPayment,
    │                   BankOutageSchedule, PaymentMethod, PaymentStatus
    ├── notification/   Notifier, PushNotifier, SmsNotifier, WhatsAppNotifier, NotificationLog, RideEvent
    ├── service/        RideService, MatchingService, FareService, PaymentService,
    │                   EarningsService, RatingService, CaptainService, CustomerService
    ├── time/           SimulatedClock
    ├── exception/      RideHailingException and its 10 subclasses
    └── check/          SelfCheck
```

`PlatformRules` holds every number from the business rules (GST 5%, commission 20%, 7.5 km match radius,
₹500 cash limit ...) so each rule has exactly one value.

## Where each OOPs concept is used

| Concept | Where |
|---|---|
| Encapsulation | All fields are `private`. `Ride` has **no `setStatus()`**: status changes only through `assignCaptain()`, `markArrived()`, `start()`, `complete()`, `markPaymentPending()`, `cancel()`, `releaseCaptain()`, each of which checks the current status first (`Ride.checkStatus()`). `Customer.getRideHistory()` returns an unmodifiable list. |
| Abstraction (abstract class) | `User`, `Vehicle`, `Cab` (plus `OneTimePayment`, the shared base of the three payments) |
| Abstraction (interface) | `Payable`, `Notifier` (with a `default handles()` method) |
| Hierarchical inheritance | `User -> Customer / Captain`, `Vehicle -> Bike / Auto / Cab` |
| Multilevel inheritance | `Vehicle -> Cab -> CabEconomy / CabPremium` |
| Runtime polymorphism | `Vehicle.calculateBaseFare()` is written once and calls the overridden `baseFare()`, `perKmRate()`, `perMinuteRate()`, `minimumFare()`. `Vehicle.travelMinutes()` calls the overridden speeds; `CabPremium` overrides `averageSpeedKmph()`. `Cab.toString()` reuses `super.toString()`. |
| Dynamic dispatch | `PaymentService.collect()` calls `payable.pay(amount)` without knowing whether it is UPI, cash or wallet (no `instanceof`). `RideService.notify()` calls `notifier.handles()` / `notify()` on a `List<Notifier>` without knowing the kind. |
| Method overloading | `Captain` has three constructors chained with `this(...)`. `Vehicle(reg, model)` calls `this(reg, model, "White")`. `RideService.bookRide(...)` has three versions (cash by default / with payment method / with coupon). `Money.of(long / String / BigDecimal)`, `Money.times(double / BigDecimal)`, `RideService.pay(ride)` / `pay(ride, method)`. |
| Composition | `Captain` **has-a** `Vehicle`: `private final`, required in every constructor, never replaced. |
| Aggregation | `Ride` **refers to** a `Customer` (through `RideRequest`) and a `Captain`, who exist before and after the ride. |
| Immutability / value objects | `Money` (final class, private constructor, every operation returns a new object), `Location`, and the records `FareReceipt`, `FareEstimate`, `RideRequest`, `OutstandingFee`, `TimelineEntry`. `FareReceipt` stores only line items and *calculates* trip fare, subtotal, GST and total, so they can never disagree. |
| Enums with fields and methods | `VehicleType` (seats, fees, `canCarry()`), `RideStatus` (`label`, `active`, `canBeCancelled()`), `CaptainStatus` (`canReceiveOffers()`), `PaymentMethod`, `CancellationReason` (with a nested `Party` enum and `canBeUsedBy()`), `RideEvent` (`isImportant()`) |
| `static` members | ID counters (`Customer.nextNumber` -> `CUS-1001`, `Captain` -> `CAP-2001`, `Ride` -> `RIDE-5001`), `PlatformRules.GST_PERCENT` / `COMMISSION_PERCENT` ..., `Money.ZERO`, `ChennaiPlaces.EGMORE` ..., static nested class `EarningsService.DayEarnings` |
| `final` keyword | final classes `Money`, `Location`, `Bike`, `Auto`, `CabEconomy`, `CabPremium`; final methods `Vehicle.calculateBaseFare()`, `Vehicle.travelMinutes()`, `User.moveTo()`, `User.equals()` / `hashCode()`, `Cab.peakSpeedKmph()`; final fields everywhere a value is set once |
| `equals()` / `hashCode()` / `toString()` | Entity equality by id: `User`, `Ride` (and `Vehicle` by registration number). Value equality: `Money` by amount, `Location` by coordinates (the name is only a label). |
| Custom exceptions | Checked `RideHailingException` with 10 subclasses; `InvalidOtpException` carries `attemptsLeft`, `InsufficientWalletBalanceException` carries `balance` and `required`. |
| Narrowing checked exceptions | `Payable.pay()` declares `RideHailingException`; `WalletPayment.pay()` narrows it to `InsufficientWalletBalanceException`; `UpiPayment.pay()` and `CashPayment.pay()` declare none (a bank outage is returned as `FAILED`). |
| Open/closed principle (bonus) | `WhatsAppNotifier` was added by putting one more entry in the notifier list in `ChennaiWorld`; `RideService` did not change. |

## Checked vs unchecked exceptions

- **Business outcomes are checked** (`RideHailingException` and subclasses): no captain nearby, wrong OTP,
  low wallet balance, a booking outside Chennai, a payment still pending. These are normal things that
  happen to real users, and the compiler forces every caller to decide what to tell the customer or
  captain. `ChennaiRideApp` catches every one and prints a friendly line such as
  `x InvalidBookingException: Unknown coupon FREERIDE`, so the program never ends with a stack trace.
- **Programming mistakes are unchecked** (the JDK's `IllegalArgumentException` / `IllegalStateException`):
  negative money, a malformed number plate, a null location, a rating of 7 stars, reusing a payment
  object. No user action can cause these in a correct program, so forcing every caller to catch them
  would only add noise; they should fail fast during development.

## Business rules implemented

- **Booking:** pickup and drop inside Chennai Metro, trip 0.5 to 60 km, no active ride, no unpaid ride,
  seats, pickup within 1 km of the customer, coupon known and not used before.
- **Matching:** KYC verified and online, free since before now, same vehicle type, within 7.5 km, not
  blocked for cash on a cash ride, has not rejected or cancelled this ride. Nearest first (ties by id);
  captains reject trips longer than their preferred length; 3 rejections or nobody left cancels the ride.
  `MatchingService.ineligibilityReason()` explains every skip (`too far (8.6 km at Guindy)`, `blocked for cash rides (owes ₹507.21)`).
- **Fares:** surge locked at booking (peak, hotspot, demand vs supply, capped at 2.0x), waiting charge after
  3 free minutes, night charge 20% from 11 PM to 5 AM, `FIRSTRIDE` coupon, unpaid fees from earlier rides,
  5% GST. Worked Examples 1, 2 and 3 are reproduced to the paisa in `SelfCheck`.
- **During the trip:** no teleporting (a captain cannot arrive, and a trip cannot end, before the travel
  time), 3 wrong OTPs cancel the ride, change destination once, end early.
- **Cancellations:** free while searching or within 2 minutes; late-cancel fee after that; no-show fee after
  5 minutes of waiting; captain cancelling sends the ride back to matching. Fees are charged on the
  customer's next paid ride and paid to the captain who lost their time.
- **Payment and earnings:** failure leaves the ride `PAYMENT_PENDING` and blocks new bookings; retry with
  any method; a completed ride can never be paid twice. 20% commission; cash captains owe the platform
  what is not theirs and are blocked from cash rides above ₹500 until they `settleDues()`.
  `EarningsService.isBalanced()` checks `paid = captains + commission + GST = cash + digital`.
- **Ratings:** only completed rides, once per side, leaderboard with an explicit `Comparator`, captains
  flagged below 4.0 after 5+ ratings.

## Class diagram

```mermaid
classDiagram
    class User {
        <<abstract>>
        -id
        -name
        -phone
        -location
        +getRole()*
        +receiveRating()
    }
    class Customer {
        -upiId
        -walletBalance
        -rideHistory
        -outstandingFees
        -usedCoupons
    }
    class Captain {
        -vehicle
        -status
        -duesOwed
        +goOnline()
        +acceptRide()
        +settleDues()
    }
    class Vehicle {
        <<abstract>>
        +calculateBaseFare()
        +travelMinutes()
        +baseFare()*
        +perKmRate()*
    }
    class Cab {
        <<abstract>>
        +luggageCapacity()*
        +hasAirConditioning()
    }
    class Ride {
        -status
        -otp
        -surge
        -route
        -timeline
        +start()
        +cancel()
        +complete()
    }
    class Payable {
        <<interface>>
        +pay(Money)
    }
    class Notifier {
        <<interface>>
        +notify()
        +handles()
    }
    User <|-- Customer
    User <|-- Captain
    Vehicle <|-- Bike
    Vehicle <|-- Auto
    Vehicle <|-- Cab
    Cab <|-- CabEconomy
    Cab <|-- CabPremium
    Captain *-- Vehicle : has-a
    Ride o-- Customer
    Ride o-- Captain
    Ride --> FareReceipt
    Payable <|.. UpiPayment
    Payable <|.. CashPayment
    Payable <|.. WalletPayment
    Notifier <|.. PushNotifier
    Notifier <|.. SmsNotifier
    Notifier <|.. WhatsAppNotifier
    RideService --> MatchingService
    RideService --> FareService
    RideService --> PaymentService
    RideService --> EarningsService
    RideService --> "many" Notifier
```

## The simulated day (seed data)

5 customers (Arun, Priya, Karthik, Meena, Lakshmi) and 9 captains, two or more per vehicle type:
Suresh still has KYC pending, Murugan joins with ₹470 of cash dues, Vijay only takes trips up to 12 km,
and Senthil joins with a 3.5-star history (so he ends the day flagged). A bank outage for `okaxis`
runs from 3 PM to 4 PM. See `output.txt` for the full run.
