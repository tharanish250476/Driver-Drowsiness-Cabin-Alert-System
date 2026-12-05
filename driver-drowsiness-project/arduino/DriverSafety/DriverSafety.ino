#include <Wire.h>
#include <DIYables_LCD_I2C.h>

// LCD configuration
DIYables_LCD_I2C lcd(0x27, 8, 9);

// ESP32-S3 pin configuration
#define IR_SENSOR 4
#define BUZZER 5
#define RED_LED 6
#define GREEN_LED 7

// Drowsiness detection time
const unsigned long ALERT_TIME = 2000;

unsigned long eyeClosedTime = 0;

bool eyeClosed = false;
bool alertActive = false;

int previousState = -1;

// How long the eyes stayed closed in the last drowsiness episode (ms).
// Sent to the Java backend when the driver becomes normal again.
unsigned long lastClosedMs = 0;

void setup()
{
  Serial.begin(115200);

  // Configure pins
  pinMode(IR_SENSOR, INPUT);
  pinMode(RED_LED, OUTPUT);
  pinMode(GREEN_LED, OUTPUT);

  // Configure passive buzzer
  if (ledcAttach(BUZZER, 2000, 8))
  {
    Serial.println("Buzzer Ready");
  }
  else
  {
    Serial.println("Buzzer setup failed!");
  }

  ledcWriteTone(BUZZER, 0);

  // Initialize I2C LCD
  Wire.begin(8, 9);

  lcd.init();
  lcd.backlight();

  lcd.setCursor(0, 0);
  lcd.print("Driver Safety");

  lcd.setCursor(0, 1);
  lcd.print("System Starting");

  delay(2000);
  lcd.clear();

  // Tell the Java backend the board is up
  Serial.println("READY");
}

void loop()
{
  int sensorValue = digitalRead(IR_SENSOR);

  // LOW = Eyes open
  // HIGH = Eyes closed

  if (sensorValue == HIGH)
  {
    if (!eyeClosed)
    {
      eyeClosed = true;
      eyeClosedTime = millis();
    }

    if (millis() - eyeClosedTime >= ALERT_TIME)
    {
      alertActive = true;
    }
  }
  else
  {
    if (alertActive)
    {
      lastClosedMs = millis() - eyeClosedTime;
    }

    eyeClosed = false;
    alertActive = false;
  }

  if (alertActive)
  {
    drowsinessAlert();
  }
  else
  {
    normalCondition();
  }

  delay(50);
}

// Normal condition
void normalCondition()
{
  digitalWrite(GREEN_LED, HIGH);
  digitalWrite(RED_LED, LOW);

  // Buzzer OFF
  ledcWriteTone(BUZZER, 0);

  if (previousState != 0)
  {
    lcd.clear();

    lcd.setCursor(0, 0);
    lcd.print("Driver Normal");

    lcd.setCursor(0, 1);
    lcd.print("Stay Alert");

    Serial.println("Driver Normal");

    // Line for the Java backend: EVENT,<status>,<ms eyes were closed>
    Serial.print("EVENT,NORMAL,");
    Serial.println(lastClosedMs);
    lastClosedMs = 0;

    previousState = 0;
  }
}

// Drowsiness alert
void drowsinessAlert()
{
  digitalWrite(GREEN_LED, LOW);
  digitalWrite(RED_LED, HIGH);

  // Buzzer ON through BC547
  ledcWriteTone(BUZZER, 2000);

  if (previousState != 1)
  {
    lcd.clear();

    lcd.setCursor(0, 0);
    lcd.print("DROWSINESS!");

    lcd.setCursor(0, 1);
    lcd.print("Take a Rest");

    Serial.println("DROWSINESS ALERT!");

    // Line for the Java backend
    Serial.print("EVENT,DROWSY,");
    Serial.println(millis() - eyeClosedTime);

    previousState = 1;
  }
}
