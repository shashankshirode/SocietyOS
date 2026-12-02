-- Society OS V9: Production Seed Data — Palm Grove Heights, Personas, GL, Billing, Configurable Vendor Templates & Devices

INSERT INTO society (id, slug, code, name, legal_name, category, address_line1, city, state, pincode, total_units, is_publicly_discoverable, is_verified, status, plan_code)
VALUES (
    '11111111-1111-4111-8111-000000000001'::uuid,
    'palm-grove-heights',
    'soc-palm-grove-01',
    'Palm Grove Heights',
    'Palm Grove Heights Co-operative Housing Society Ltd',
    'Residential Community',
    'Plot 42, Baner Pashan Link Road',
    'Pune',
    'Maharashtra',
    '411045',
    120,
    TRUE,
    TRUE,
    'ACTIVE',
    'ENTERPRISE'
)
ON CONFLICT (slug) DO UPDATE SET code = EXCLUDED.code, is_publicly_discoverable = TRUE, is_verified = TRUE, status = 'ACTIVE';

-- Persons & Users (matching frontend personaRegistry mobile numbers)
INSERT INTO person (id, phone_e164, country_code, full_name, email) VALUES
    ('22222222-2222-4222-8222-000000000001'::uuid, '+919876543210', '+91', 'Rohan Sharma', 'rohan.sharma@societyos.in'),
    ('22222222-2222-4222-8222-000000000002'::uuid, '+919876543211', '+91', 'Sunita Sharma', 'sunita.sharma@societyos.in'),
    ('22222222-2222-4222-8222-000000000003'::uuid, '+919876543212', '+91', 'Amit Sharma', 'amit.sharma@societyos.in'),
    ('22222222-2222-4222-8222-000000000004'::uuid, '+919876543213', '+91', 'Priya Mehta', 'priya.mehta@societyos.in'),
    ('22222222-2222-4222-8222-000000000005'::uuid, '+919876543214', '+91', 'Vikram Singh', 'guard.main@societyos.in'),
    ('22222222-2222-4222-8222-000000000006'::uuid, '+919876543215', '+91', 'Rajesh Kumar', 'facility.manager@societyos.in'),
    ('22222222-2222-4222-8222-000000000007'::uuid, '+919876543216', '+91', 'Meera Iyer', 'treasurer@societyos.in'),
    ('22222222-2222-4222-8222-000000000008'::uuid, '+919876543217', '+91', 'Suresh Patil', 'secretary@societyos.in'),
    ('22222222-2222-4222-8222-000000000099'::uuid, '+919876543299', '+91', 'Platform Admin', 'superadmin@societyos.io')
ON CONFLICT (phone_e164) DO NOTHING;

INSERT INTO user_account (id, code, person_id, phone_e164, email, is_platform_admin, status) VALUES
    ('33333333-3333-4333-8333-000000000001'::uuid, 'usr-rohan-01',   '22222222-2222-4222-8222-000000000001'::uuid, '+919876543210', 'rohan.sharma@societyos.in', FALSE, 'ACTIVE'),
    ('33333333-3333-4333-8333-000000000002'::uuid, 'usr-sunita-02',  '22222222-2222-4222-8222-000000000002'::uuid, '+919876543211', 'sunita.sharma@societyos.in', FALSE, 'ACTIVE'),
    ('33333333-3333-4333-8333-000000000003'::uuid, 'usr-amit-03',    '22222222-2222-4222-8222-000000000003'::uuid, '+919876543212', 'amit.sharma@societyos.in', FALSE, 'ACTIVE'),
    ('33333333-3333-4333-8333-000000000004'::uuid, 'usr-priya-04',   '22222222-2222-4222-8222-000000000004'::uuid, '+919876543213', 'priya.mehta@societyos.in', FALSE, 'ACTIVE'),
    ('33333333-3333-4333-8333-000000000005'::uuid, 'usr-vikram-05',  '22222222-2222-4222-8222-000000000005'::uuid, '+919876543214', 'guard.main@societyos.in', FALSE, 'ACTIVE'),
    ('33333333-3333-4333-8333-000000000006'::uuid, 'usr-rajesh-06',  '22222222-2222-4222-8222-000000000006'::uuid, '+919876543215', 'facility.manager@societyos.in', FALSE, 'ACTIVE'),
    ('33333333-3333-4333-8333-000000000007'::uuid, 'usr-meera-07',   '22222222-2222-4222-8222-000000000007'::uuid, '+919876543216', 'treasurer@societyos.in', FALSE, 'ACTIVE'),
    ('33333333-3333-4333-8333-000000000008'::uuid, 'usr-suresh-08',  '22222222-2222-4222-8222-000000000008'::uuid, '+919876543217', 'secretary@societyos.in', FALSE, 'ACTIVE'),
    ('33333333-3333-4333-8333-000000000099'::uuid, 'usr-super-09',   '22222222-2222-4222-8222-000000000099'::uuid, '+919876543299', 'superadmin@societyos.io', TRUE, 'ACTIVE')
ON CONFLICT (phone_e164) DO NOTHING;

-- Society Nodes & Units
INSERT INTO society_node (id, society_id, node_type, name, code, sort_order) VALUES
    ('44444444-4444-4444-8444-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'TOWER', 'Tower A', 'TWR-A', 1),
    ('44444444-4444-4444-8444-000000000002'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'TOWER', 'Tower B', 'TWR-B', 2),
    ('44444444-4444-4444-8444-000000000003'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'TOWER', 'Tower C', 'TWR-C', 3)
ON CONFLICT (society_id, code) DO NOTHING;

INSERT INTO unit (id, society_id, node_id, code, unit_number, wing, floor, unit_type, area_sq_ft, occupancy_status, dues_status, owner_person_id, tenant_person_id, owner_name, tenant_name, maintenance_amount, outstanding_amount) VALUES
    ('55555555-5555-4555-8555-000000000101'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '44444444-4444-4444-8444-000000000001'::uuid, 'unit-a-101', 'A-101', 'A', 1, '3BHK', 1550, 'OWNER_OCCUPIED', 'DUE', '22222222-2222-4222-8222-000000000001'::uuid, NULL, 'Rohan Sharma', NULL, 5200, 5200),
    ('55555555-5555-4555-8555-000000000202'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '44444444-4444-4444-8444-000000000002'::uuid, 'unit-b-202', 'B-202', 'B', 2, '2BHK', 1180, 'TENANT_OCCUPIED', 'CLEAR', '22222222-2222-4222-8222-000000000008'::uuid, '22222222-2222-4222-8222-000000000004'::uuid, 'Suresh Patil', 'Priya Mehta', 4500, 0),
    ('55555555-5555-4555-8555-000000000404'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '44444444-4444-4444-8444-000000000003'::uuid, 'unit-c-404', 'C-404', 'C', 4, '3BHK', 1620, 'RENTED_OUT', 'CLEAR', '22222222-2222-4222-8222-000000000001'::uuid, NULL, 'Rohan Sharma', NULL, 5400, 0),
    ('55555555-5555-4555-8555-000000000301'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '44444444-4444-4444-8444-000000000001'::uuid, 'unit-a-301', 'A-301', 'A', 3, '2BHK', 1200, 'OWNER_OCCUPIED', 'OVERDUE', '22222222-2222-4222-8222-000000000007'::uuid, NULL, 'Meera Iyer', NULL, 4500, 9600)
ON CONFLICT (society_id, unit_number) DO NOTHING;

-- Society Memberships & Multi-Home Residencies
INSERT INTO society_membership (user_id, person_id, society_id, unit_id, role, is_household_admin, status, gate_name, shift_label, verified_at) VALUES
    ('33333333-3333-4333-8333-000000000001'::uuid, '22222222-2222-4222-8222-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '55555555-5555-4555-8555-000000000101'::uuid, 'RESIDENT_OWNER', TRUE, 'ACTIVE', NULL, NULL, now()),
    ('33333333-3333-4333-8333-000000000001'::uuid, '22222222-2222-4222-8222-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '55555555-5555-4555-8555-000000000404'::uuid, 'RESIDENT_OWNER', TRUE, 'ACTIVE', NULL, NULL, now()),
    ('33333333-3333-4333-8333-000000000002'::uuid, '22222222-2222-4222-8222-000000000002'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '55555555-5555-4555-8555-000000000101'::uuid, 'RESIDENT_FAMILY', FALSE, 'ACTIVE', NULL, NULL, now()),
    ('33333333-3333-4333-8333-000000000003'::uuid, '22222222-2222-4222-8222-000000000003'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '55555555-5555-4555-8555-000000000101'::uuid, 'RESIDENT_FAMILY', FALSE, 'ACTIVE', NULL, NULL, now()),
    ('33333333-3333-4333-8333-000000000004'::uuid, '22222222-2222-4222-8222-000000000004'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '55555555-5555-4555-8555-000000000202'::uuid, 'RESIDENT_TENANT', TRUE, 'ACTIVE', NULL, NULL, now()),
    ('33333333-3333-4333-8333-000000000005'::uuid, '22222222-2222-4222-8222-000000000005'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, NULL, 'SECURITY_GUARD', FALSE, 'ACTIVE', 'Main Gate', 'Morning Shift (06:00 - 14:00)', now()),
    ('33333333-3333-4333-8333-000000000006'::uuid, '22222222-2222-4222-8222-000000000006'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, NULL, 'FACILITY_MANAGER', FALSE, 'ACTIVE', NULL, 'Day Shift (09:00 - 18:00)', now()),
    ('33333333-3333-4333-8333-000000000007'::uuid, '22222222-2222-4222-8222-000000000007'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '55555555-5555-4555-8555-000000000301'::uuid, 'TREASURER', TRUE, 'ACTIVE', NULL, NULL, now()),
    ('33333333-3333-4333-8333-000000000008'::uuid, '22222222-2222-4222-8222-000000000008'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '55555555-5555-4555-8555-000000000202'::uuid, 'SOCIETY_ADMIN', TRUE, 'ACTIVE', NULL, NULL, now()),
    ('33333333-3333-4333-8333-000000000099'::uuid, '22222222-2222-4222-8222-000000000099'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, NULL, 'SUPER_ADMIN', FALSE, 'ACTIVE', NULL, NULL, now())
ON CONFLICT DO NOTHING;

-- Feature Flags (Global defaults + Palm Grove Heights; commercial pricing remains hidden by default)
INSERT INTO feature_flag (society_id, flag_key, enabled, category, description, audit_note) VALUES
    (NULL, 'commercialHidden.subscriptionBillingUI', FALSE, 'COMMERCIAL', 'Keep pricing/subscription UI hidden during free launch', 'Initial seed'),
    (NULL, 'commercialHidden.pricingPage', FALSE, 'COMMERCIAL', 'Keep pricing page hidden', 'Initial seed'),
    (NULL, 'commercialHidden.upgradePrompts', FALSE, 'COMMERCIAL', 'Keep upgrade prompts hidden', 'Initial seed'),
    ('11111111-1111-4111-8111-000000000001'::uuid, 'resident.visitorPasses', TRUE, 'MODULE', 'Pre-approved visitor passes and QR/OTP entry', 'Enabled'),
    ('11111111-1111-4111-8111-000000000001'::uuid, 'resident.complaints', TRUE, 'MODULE', 'Resident helpdesk & SLA complaints', 'Enabled'),
    ('11111111-1111-4111-8111-000000000001'::uuid, 'resident.billing', TRUE, 'MODULE', 'Online maintenance bills & receipts', 'Enabled'),
    ('11111111-1111-4111-8111-000000000001'::uuid, 'resident.facilityBooking', TRUE, 'MODULE', 'Clubhouse, court and banquet bookings', 'Enabled'),
    ('11111111-1111-4111-8111-000000000001'::uuid, 'resident.governance', TRUE, 'MODULE', 'Meetings, resolutions, polls and bylaws', 'Enabled'),
    ('11111111-1111-4111-8111-000000000001'::uuid, 'resident.emergency', TRUE, 'MODULE', 'SOS panic alerts, escalation & senior care', 'Enabled'),
    ('11111111-1111-4111-8111-000000000001'::uuid, 'hardware.universalAdapters', TRUE, 'HARDWARE', 'Society Admin configurable device drivers', 'Enabled')
ON CONFLICT DO NOTHING;

-- Hardware Vendor Templates (Every major brand + custom generic drivers)
INSERT INTO hardware_vendor_template (template_code, vendor_name, model_family, device_type, protocol, default_port, auth_type, default_config_json, payload_mapping_json, command_templates_json, sample_webhook_payload, documentation_notes) VALUES
    ('HIKVISION_ISAPI_ANPR', 'Hikvision', 'iDS-2CD7A / DS-TCG ANPR', 'ANPR_CAMERA', 'REST_WEBHOOK', 443, 'HMAC_SHA256',
     '{"timeoutMs":5000,"verifyTls":true,"snapshotEnabled":true}'::jsonb,
     '{"plateField":"ANPR.licensePlate","confidenceField":"ANPR.confidenceLevel","timestampField":"dateTime","cameraField":"channelName"}'::jsonb,
     '{"TRIGGER_SNAPSHOT":{"method":"GET","path":"/ISAPI/Streaming/channels/101/picture"}}'::jsonb,
     '{"dateTime":"2026-11-27T10:00:00Z","channelName":"Main Gate In","ANPR":{"licensePlate":"MH12PQ4567","confidenceLevel":97}}'::jsonb,
     'Configure Hikvision Event Notification Alarm Server to POST to /api/v1/hardware/webhooks/{deviceCode}'),
    ('DAHUA_ITC_ANPR', 'Dahua', 'ITC437 / ITC215 ANPR', 'ANPR_CAMERA', 'REST_WEBHOOK', 80, 'BEARER_TOKEN',
     '{"timeoutMs":5000}'::jsonb,
     '{"plateField":"Picture.Plate.PlateNumber","confidenceField":"Picture.Plate.Confidence","timestampField":"Picture.SnapInfo.AccurateTime"}'::jsonb,
     '{"REBOOT":{"method":"POST","path":"/cgi-bin/magicBox.cgi?action=reboot"}}'::jsonb,
     '{"Picture":{"Plate":{"PlateNumber":"MH14XY1122","Confidence":94},"SnapInfo":{"AccurateTime":"2026-11-27T10:05:00Z"}}}'::jsonb,
     'Supports HTTP Event Push and snapshot metadata correlation.'),
    ('FAAC_CAME_MODBUS_BARRIER', 'FAAC / CAME / Magnetic', 'E145 / ZL38 / MHTM Controller', 'BOOM_BARRIER', 'REST_POLLING', 8080, 'API_KEY',
     '{"relayChannel":1,"autoCloseSeconds":12,"loopSensorCheck":true}'::jsonb,
     '{"statusField":"barrier.state","sensorField":"barrier.vehiclePresent"}'::jsonb,
     '{"OPEN":{"method":"POST","path":"/relay/1/pulse","body":{"durationMs":1200}},"CLOSE":{"method":"POST","path":"/relay/2/pulse","body":{"durationMs":1200}},"HOLD_OPEN":{"method":"POST","path":"/relay/1/latch","body":{"state":true}},"EMERGENCY_OPEN":{"method":"POST","path":"/relay/1/latch","body":{"state":true}}}'::jsonb,
     '{"barrier":{"state":"CLOSED","vehiclePresent":true}}'::jsonb,
     'Works with any IP relay / Modbus-to-REST gate bridge controlling FAAC, CAME, BFT, Magnetic, or Godrej boom barriers.'),
    ('IMPINJ_ZEBRA_UHF_RFID', 'Impinj / Zebra / ThingMagic', 'R700 / FX9600 UHF Reader', 'RFID_READER', 'REST_WEBHOOK', 8080, 'API_KEY',
     '{"antennaPorts":[1,2],"rssiThreshold":-65,"debounceSeconds":10}'::jsonb,
     '{"tagUidField":"tagInventoryEvent.epcHex","antennaField":"tagInventoryEvent.antennaPort","rssiField":"tagInventoryEvent.peakRssiCdbm"}'::jsonb,
     '{"HEALTH":{"method":"GET","path":"/api/v1/status"}}'::jsonb,
     '{"tagInventoryEvent":{"epcHex":"E28011700000020F9A12B401","antennaPort":1,"peakRssiCdbm":-42}}'::jsonb,
     'Supports long-range FASTag / EPC Gen2 windshield RFID readers.'),
    ('ZKTECO_ESSL_ADMS', 'ZKTeco / eSSL', 'SpeedFace / K40 / X990 ADMS', 'BIOMETRIC_DEVICE', 'ZK_ADMS_PUSH', 4370, 'API_KEY',
     '{"pushProtocol":"ADMS","timezone":"Asia/Kolkata","punchOnly":true}'::jsonb,
     '{"employeeCodeField":"pin","timestampField":"punchTime","punchTypeField":"status"}'::jsonb,
     '{"SYNC_TIME":{"method":"POST","path":"/iclock/command","body":{"cmd":"SET OPTIONS DateTime"}},"REBOOT":{"method":"POST","path":"/iclock/command","body":{"cmd":"REBOOT"}}}'::jsonb,
     '{"pin":"EMP-SEC-01","punchTime":"2026-11-27T06:02:14Z","status":"CHECK_IN"}'::jsonb,
     'Stores ONLY attendance punch timestamps and employee code hashes. Raw biometric templates stay isolated inside device firmware.'),
    ('MATRIX_COSEC_BIOMETRIC', 'Matrix COSEC', 'Vega / Path / Door Controller', 'BIOMETRIC_DEVICE', 'REST_POLLING', 80, 'BASIC_AUTH',
     '{"pollMinutes":5,"punchOnly":true}'::jsonb,
     '{"employeeCodeField":"UserId","timestampField":"EventDateTime","punchTypeField":"InOut"}'::jsonb,
     '{"POLL_PUNCHES":{"method":"GET","path":"/COSEC/api.svc/v2/attendance-daily"}}'::jsonb,
     '{"UserId":"EMP-FAC-01","EventDateTime":"2026-11-27T08:58:00Z","InOut":"IN"}'::jsonb,
     'Enterprise COSEC API v2 attendance punch collector.'),
    ('AXIS_ONVIF_CCTV', 'Axis / Bosch / Hanwha', 'ONVIF Profile S/T NVR', 'CCTV_CAMERA', 'ONVIF_RTSP', 554, 'DIGEST_AUTH',
     '{"rtspPort":554,"onvifPort":80,"tokenExpiryMinutes":15}'::jsonb,
     '{"cameraIdField":"cameraId","motionField":"topic","timestampField":"utcTime"}'::jsonb,
     '{"ISSUE_TEMP_STREAM_TOKEN":{"method":"POST","path":"/api/streams/token"}}'::jsonb,
     '{"cameraId":"CAM-GATE-01","topic":"tns1:RuleEngine/CellMotionDetector","utcTime":"2026-11-27T10:15:00Z"}'::jsonb,
     'Generates audited short-lived stream tokens; video traffic flows directly from local NVR/proxy.'),
    ('ELMEASURE_SCHNEIDER_METER', 'Elmeasure / Schneider / Secure', 'ModBus-MQTT Smart Energy/Water Gateway', 'SMART_ELECTRICITY_METER', 'MODBUS_TCP_BRIDGE', 502, 'API_KEY',
     '{"slaveStartId":1,"unitOfMeasure":"kWh","pollIntervalSeconds":300}'::jsonb,
     '{"meterSerialField":"meterId","unitLabelField":"unitLabel","readingField":"totalKwh","timestampField":"timestamp"}'::jsonb,
     '{"READ_ALL":{"method":"POST","path":"/modbus/poll"}}'::jsonb,
     '{"meterId":"ELM-A101","unitLabel":"A-101","totalKwh":4812.45,"timestamp":"2026-11-27T10:00:00Z"}'::jsonb,
     'Supports dual-source EB + DG electricity meters, ultrasonic water meters, and piped gas meters via gateway push or CSV import.'),
    ('OCPP_16J_EV_CHARGER', 'ABB / Delta / Tata Power / Kazam', 'OCPP 1.6J EVSE Controller', 'EV_CHARGER', 'OCPP_1_6J', 9000, 'BEARER_TOKEN',
     '{"ocppVersion":"1.6J","ratePerKwh":12.50}'::jsonb,
     '{"connectorField":"connectorId","transactionField":"transactionId","energyField":"meterValueKwh","statusField":"status"}'::jsonb,
     '{"REMOTE_START":{"method":"POST","path":"/ocpp/RemoteStartTransaction"},"REMOTE_STOP":{"method":"POST","path":"/ocpp/RemoteStopTransaction"}}'::jsonb,
     '{"connectorId":"1","transactionId":"TX-EV-9001","meterValueKwh":18.4,"status":"CHARGING"}'::jsonb,
     'Compatible with any OCPP 1.6J or 2.0.1 EV charger OEM via Society OS OCPP webhook bridge.'),
    ('GENERIC_REST_WEBHOOK', 'Generic / Custom Vendor', 'Any HTTP/JSON Controller or Gateway', 'BOOM_BARRIER', 'REST_WEBHOOK', 443, 'HMAC_SHA256',
     '{"customHeaders":{},"retryCount":3}'::jsonb,
     '{"eventTypeField":"event","unitField":"unit","valueField":"value","timestampField":"timestamp"}'::jsonb,
     '{"CUSTOM_ACTION":{"method":"POST","path":"/action","body":{"command":"TRIGGER"}}}'::jsonb,
     '{"event":"DEVICE_EVENT","unit":"A-101","value":"OK","timestamp":"2026-11-27T10:00:00Z"}'::jsonb,
     'Universal custom webhook + outbound HTTP adapter configurable for any vendor make or model.'),
    ('GENERIC_MQTT_BRIDGE', 'Generic / Custom MQTT', 'Any MQTT / LoRaWAN Gateway', 'IOT_SENSOR', 'MQTT_BRIDGE', 8883, 'TLS_CERT',
     '{"topicPattern":"society/+/telemetry/#","qos":1}'::jsonb,
     '{"sensorField":"deviceCode","metricField":"metric","valueField":"reading","timestampField":"ts"}'::jsonb,
     '{"PUBLISH":{"method":"POST","path":"/mqtt/publish"}}'::jsonb,
     '{"deviceCode":"SENS-WTP-01","metric":"water_level_pct","reading":84.2,"ts":"2026-11-27T10:00:00Z"}'::jsonb,
     'Bridges MQTT sensors (STP, water tanks, DG fuel, fire panels, lift controllers) into Society OS.'),
    ('CSV_METER_BATCH_IMPORT', 'Any Utility / Sub-meter Vendor', 'CSV / Excel Bulk Meter Import', 'SMART_WATER_METER', 'CSV_FILE_IMPORT', NULL, 'NONE',
     '{"delimiter":",","hasHeader":true,"unitColumn":"unit_label","valueColumn":"reading_value"}'::jsonb,
     '{"unitLabelField":"unit_label","meterSerialField":"meter_serial","readingField":"reading_value"}'::jsonb,
     '{}'::jsonb,
     '{"unit_label":"A-101","meter_serial":"WTR-A101","reading_value":124.5}'::jsonb,
     'Fallback manual/scheduled CSV import for societies with non-networked smart meters.')
ON CONFLICT (template_code) DO NOTHING;

-- Configured Hardware Devices for Palm Grove Heights
INSERT INTO hardware_device (id, society_id, device_code, name, device_type, vendor_name, model_name, firmware_version, serial_number, protocol, endpoint_url, auth_type, credential_ref_masked, template_code, location, gate_name, config_json, payload_mapping_json, command_templates_json, connection_status, enabled) VALUES
    ('66666666-6666-4666-8666-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'DEV-BAR-MAIN-IN', 'Main Gate Boom Barrier', 'BOOM_BARRIER', 'FAAC', 'B614 Automatic', 'v4.2.1', 'FAAC-99281', 'REST_POLLING', 'https://gate-gw.palmgrove.local/api/barrier/main', 'API_KEY', 'key_***918a', 'FAAC_CAME_MODBUS_BARRIER', 'Main Entry Gate', 'Main Gate', '{"autoCloseSeconds":10}'::jsonb, '{"statusField":"barrier.state"}'::jsonb, '{"OPEN":{"method":"POST","path":"/open"}}'::jsonb, 'CONNECTED', TRUE),
    ('66666666-6666-4666-8666-000000000002'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'DEV-ANPR-MAIN-IN', 'Main Gate ANPR Camera', 'ANPR_CAMERA', 'Hikvision', 'iDS-2CD7A26G0/P-IZHS', 'V5.7.12', 'HIK-ANPR-4402', 'REST_WEBHOOK', 'https://nvr.palmgrove.local/ISAPI', 'HMAC_SHA256', 'hmac_***31c4', 'HIKVISION_ISAPI_ANPR', 'Main Entry Lane 1', 'Main Gate', '{"confidenceThreshold":85}'::jsonb, '{"plateField":"ANPR.licensePlate","confidenceField":"ANPR.confidenceLevel"}'::jsonb, '{}'::jsonb, 'CONNECTED', TRUE),
    ('66666666-6666-4666-8666-000000000003'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'DEV-RFID-MAIN-IN', 'Main Gate UHF RFID Reader', 'RFID_READER', 'Impinj', 'R700 Enterprise', '8.2.0', 'IMP-R700-118', 'REST_WEBHOOK', 'https://rfid.palmgrove.local/reader1', 'API_KEY', 'rfid_***8821', 'IMPINJ_ZEBRA_UHF_RFID', 'Main Entry Overhead Gantry', 'Main Gate', '{"rssiThreshold":-65}'::jsonb, '{"tagUidField":"tagInventoryEvent.epcHex"}'::jsonb, '{}'::jsonb, 'CONNECTED', TRUE),
    ('66666666-6666-4666-8666-000000000004'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'DEV-BIO-GUARD-01', 'Security & Staff Biometric Terminal', 'BIOMETRIC_DEVICE', 'ZKTeco', 'SpeedFace-V5L', 'ZAM180-NF', 'ZKT-55102', 'ZK_ADMS_PUSH', 'https://biometric.palmgrove.local/iclock', 'API_KEY', 'adms_***7702', 'ZKTECO_ESSL_ADMS', 'Main Guard Cabin', 'Main Gate', '{"punchOnly":true}'::jsonb, '{"employeeCodeField":"pin","timestampField":"punchTime"}'::jsonb, '{}'::jsonb, 'CONNECTED', TRUE),
    ('66666666-6666-4666-8666-000000000005'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'DEV-MTR-GW-01', 'Tower A-C Smart Energy & Water Concentrator', 'SMART_ELECTRICITY_METER', 'Elmeasure', 'LG+5220 Modbus Gateway', 'v2.9.0', 'ELM-GW-701', 'MODBUS_TCP_BRIDGE', 'https://meters.palmgrove.local/modbus', 'API_KEY', 'mtr_***5501', 'ELMEASURE_SCHNEIDER_METER', 'Basement Electrical Room', NULL, '{"unitOfMeasure":"kWh"}'::jsonb, '{"unitLabelField":"unitLabel","readingField":"totalKwh"}'::jsonb, '{}'::jsonb, 'CONNECTED', TRUE),
    ('66666666-6666-4666-8666-000000000006'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'DEV-EV-BASEMENT-01', 'Basement EV Charger Bay 1', 'EV_CHARGER', 'Delta Electronics', 'AC Max 22kW', 'OCPP-1.6J', 'DLT-EV-221', 'OCPP_1_6J', 'https://ocpp.palmgrove.local/1.6J', 'BEARER_TOKEN', 'ocpp_***4409', 'OCPP_16J_EV_CHARGER', 'Basement B1 Pillar 4', NULL, '{"ratePerKwh":12.50}'::jsonb, '{"energyField":"meterValueKwh"}'::jsonb, '{"REMOTE_START":{"method":"POST","path":"/start"}}'::jsonb, 'CONNECTED', TRUE)
ON CONFLICT (society_id, device_code) DO NOTHING;

-- Chart of Accounts & Charge Heads
INSERT INTO chart_of_account (id, society_id, account_code, account_name, account_type, opening_balance, current_balance) VALUES
    ('77777777-7777-4777-8777-000000001010'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '1010', 'Cash & Imprest on Hand', 'ASSET', 25000.00, 32500.00),
    ('77777777-7777-4777-8777-000000001020'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '1020', 'HDFC Society Current Account', 'ASSET', 1425000.00, 1584200.00),
    ('77777777-7777-4777-8777-000000001100'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '1100', 'Member Maintenance Receivable', 'ASSET', 0.00, 14800.00),
    ('77777777-7777-4777-8777-000000002010'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '2010', 'Security Deposits Payable', 'LIABILITY', 150000.00, 155000.00),
    ('77777777-7777-4777-8777-000000002100'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '2100', 'GST Output & TDS Payable', 'LIABILITY', 12000.00, 18450.00),
    ('77777777-7777-4777-8777-000000003000'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '3000', 'Society Sinking & General Reserve', 'EQUITY', 1288000.00, 1288000.00),
    ('77777777-7777-4777-8777-000000004010'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '4010', 'Monthly Maintenance Income', 'INCOME', 0.00, 19600.00),
    ('77777777-7777-4777-8777-000000004020'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '4020', 'Facility & Amenity Revenue', 'INCOME', 0.00, 8500.00),
    ('77777777-7777-4777-8777-000000005010'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '5010', 'Facility, Security & AMC Expenses', 'EXPENSE', 0.00, 42000.00)
ON CONFLICT (society_id, account_code) DO NOTHING;

INSERT INTO charge_head (id, society_id, name, charge_type, calculation_method, default_amount, tax_applicable, gst_rate, sac_code, gl_income_account_id, description) VALUES
    ('77777777-7777-4777-8777-100000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'General Maintenance', 'RECURRING', 'PER_SQ_FT', 3500.00, FALSE, 0.00, '999599', '77777777-7777-4777-8777-000000004010'::uuid, 'Base CHS monthly maintenance'),
    ('77777777-7777-4777-8777-100000000002'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'Sinking Fund', 'RECURRING', 'FLAT_PER_UNIT', 800.00, FALSE, 0.00, '999599', '77777777-7777-4777-8777-000000003000'::uuid, 'Statutory building sinking reserve'),
    ('77777777-7777-4777-8777-100000000003'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'Water & Common Utilities', 'RECURRING', 'FLAT_PER_UNIT', 900.00, TRUE, 18.00, '999599', '77777777-7777-4777-8777-000000004010'::uuid, 'Treated water + common area DG/lighting')
ON CONFLICT (society_id, name) DO NOTHING;

-- Sample Facilities
INSERT INTO facility (id, society_id, name, category, location, description, capacity, hourly_rate, deposit_amount, open_time, close_time, requires_approval) VALUES
    ('88888888-8888-4888-8888-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'Clubhouse Banquet Hall', 'BANQUET', 'Clubhouse Ground Floor', 'Air-conditioned event hall with AV system', 120, 1500.00, 5000.00, '08:00', '22:00', TRUE),
    ('88888888-8888-4888-8888-000000000002'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'Badminton Court 1', 'SPORTS', 'Sports Complex Level 1', 'Wooden synthetic indoor court', 4, 200.00, 0.00, '06:00', '22:00', FALSE),
    ('88888888-8888-4888-8888-000000000003'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'Guest Suite A', 'GUEST_ROOM', 'Tower A Mezzanine', 'Furnished guest suite with attached bath', 3, 1800.00, 1000.00, '00:00', '23:59', TRUE)
ON CONFLICT DO NOTHING;

-- Sample Billing Cycle, Bills & Balanced GL
INSERT INTO billing_cycle (id, society_id, cycle_name, month, year, billing_period_start, billing_period_end, due_date, status, total_units, published_bills_count, total_amount, collected_amount, outstanding_amount, created_by, calculated_at, published_at) VALUES
    ('99999999-9999-4999-8999-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'November 2026 Maintenance', 'NOVEMBER', 2026, '2026-11-01', '2026-11-30', '2026-12-05', 'PUBLISHED', 4, 4, 19600.00, 4800.00, 14800.00, 'Meera Iyer', now() - interval '5 days', now() - interval '4 days')
ON CONFLICT DO NOTHING;

INSERT INTO bill (id, society_id, billing_cycle_id, bill_number, unit_id, unit_number, wing, owner_name, tenant_name, resident_user_id, period_label, due_date, previous_due, current_charges, tax_amount, penalty_amount, total_amount, paid_amount, balance_amount, status, charge_breakup, published_at) VALUES
    ('99999999-9999-4999-8999-100000000101'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '99999999-9999-4999-8999-000000000001'::uuid, 'PGH-2026-11-A101', '55555555-5555-4555-8555-000000000101'::uuid, 'A-101', 'A', 'Rohan Sharma', NULL, '33333333-3333-4333-8333-000000000001'::uuid, 'Nov 2026', '2026-12-05', 0.00, 5038.00, 162.00, 0.00, 5200.00, 0.00, 5200.00, 'UNPAID', '[{"charge_head":"General Maintenance","amount":3500},{"charge_head":"Sinking Fund","amount":800},{"charge_head":"Water & Common Utilities (incl GST)","amount":900}]'::jsonb, now() - interval '4 days'),
    ('99999999-9999-4999-8999-100000000202'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '99999999-9999-4999-8999-000000000001'::uuid, 'PGH-2026-11-B202', '55555555-5555-4555-8555-000000000202'::uuid, 'B-202', 'B', 'Suresh Patil', 'Priya Mehta', '33333333-3333-4333-8333-000000000004'::uuid, 'Nov 2026', '2026-12-05', 0.00, 4360.00, 140.00, 0.00, 4500.00, 4500.00, 0.00, 'PAID', '[{"charge_head":"General Maintenance","amount":3000},{"charge_head":"Sinking Fund","amount":700},{"charge_head":"Water & Common Utilities (incl GST)","amount":800}]'::jsonb, now() - interval '4 days'),
    ('99999999-9999-4999-8999-100000000301'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '99999999-9999-4999-8999-000000000001'::uuid, 'PGH-2026-11-A301', '55555555-5555-4555-8555-000000000301'::uuid, 'A-301', 'A', 'Meera Iyer', NULL, '33333333-3333-4333-8333-000000000007'::uuid, 'Nov 2026', '2026-12-05', 5100.00, 4360.00, 140.00, 0.00, 9600.00, 0.00, 9600.00, 'OVERDUE', '[{"charge_head":"Arrears","amount":5100},{"charge_head":"General Maintenance","amount":4500}]'::jsonb, now() - interval '4 days')
ON CONFLICT (society_id, bill_number) DO NOTHING;

INSERT INTO ledger_transaction (id, society_id, entry_number, transaction_date, reference_type, reference_id, description, total_debit, total_credit, posted_by) VALUES
    ('aaaaaaaa-aaaa-4aaa-8aaa-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'JV-2026-0001', '2026-11-23', 'BILLING_CYCLE', '99999999-9999-4999-8999-000000000001', 'November 2026 maintenance billing recognition', 19300.00, 19300.00, 'Meera Iyer'),
    ('aaaaaaaa-aaaa-4aaa-8aaa-000000000002'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'RCP-2026-0001', '2026-11-24', 'PAYMENT', 'B-202-NOV', 'Maintenance payment received from B-202 via UPI', 4500.00, 4500.00, 'System Gateway')
ON CONFLICT (society_id, entry_number) DO NOTHING;

INSERT INTO ledger_line (id, transaction_id, society_id, account_id, account_code, account_name, debit_amount, credit_amount, narration) VALUES
    ('bbbbbbbb-bbbb-4bbb-8bbb-000000000001'::uuid, 'aaaaaaaa-aaaa-4aaa-8aaa-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '77777777-7777-4777-8777-000000001100'::uuid, '1100', 'Member Maintenance Receivable', 19300.00, 0.00, 'Nov 2026 billing'),
    ('bbbbbbbb-bbbb-4bbb-8bbb-000000000002'::uuid, 'aaaaaaaa-aaaa-4aaa-8aaa-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '77777777-7777-4777-8777-000000004010'::uuid, '4010', 'Monthly Maintenance Income', 0.00, 18858.00, 'Maintenance income'),
    ('bbbbbbbb-bbbb-4bbb-8bbb-000000000003'::uuid, 'aaaaaaaa-aaaa-4aaa-8aaa-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '77777777-7777-4777-8777-000000002100'::uuid, '2100', 'GST Output & TDS Payable', 0.00, 442.00, 'Output GST on utilities'),
    ('bbbbbbbb-bbbb-4bbb-8bbb-000000000004'::uuid, 'aaaaaaaa-aaaa-4aaa-8aaa-000000000002'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '77777777-7777-4777-8777-000000001020'::uuid, '1020', 'HDFC Society Current Account', 4500.00, 0.00, 'B-202 UPI settlement'),
    ('bbbbbbbb-bbbb-4bbb-8bbb-000000000005'::uuid, 'aaaaaaaa-aaaa-4aaa-8aaa-000000000002'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '77777777-7777-4777-8777-000000001100'::uuid, '1100', 'Member Maintenance Receivable', 0.00, 4500.00, 'B-202 dues settled')
ON CONFLICT DO NOTHING;

-- Bank Statement & Month-End Close Seed
INSERT INTO bank_statement (id, society_id, bank_name, account_number_masked, period_start, period_end, opening_balance, closing_balance, status, imported_by) VALUES
    ('cccccccc-cccc-4ccc-8ccc-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'HDFC Bank Baner', 'XXXXXX4821', '2026-11-01', '2026-11-30', 1425000.00, 1584200.00, 'IN_PROGRESS', 'Meera Iyer')
ON CONFLICT DO NOTHING;

INSERT INTO bank_transaction (statement_id, society_id, txn_date, description, reference_number, txn_type, amount, match_status) VALUES
    ('cccccccc-cccc-4ccc-8ccc-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '2026-11-24', 'UPI-B202-PRIYA MEHTA MAINTENANCE', 'B-202-NOV', 'CREDIT', 4500.00, 'UNMATCHED'),
    ('cccccccc-cccc-4ccc-8ccc-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, '2026-11-25', 'NEFT-SCHINDLER ELEVATOR AMC Q4', 'AMC-LIFT-Q4', 'DEBIT', 28500.00, 'UNMATCHED')
ON CONFLICT DO NOTHING;

INSERT INTO month_end_close (society_id, period_year, period_month, period_label, status, checklist_json, total_debits, total_credits, unreconciled_bank_count) VALUES
    ('11111111-1111-4111-8111-000000000001'::uuid, 2026, 11, 'November 2026', 'IN_PROGRESS', '[{"key":"BILLING_PUBLISHED","label":"All billing cycles published","done":true},{"key":"BANK_RECONCILED","label":"Bank statement reconciliation completed","done":false},{"key":"GL_BALANCED","label":"Trial balance zero variance verified","done":true},{"key":"GST_TDS_REVIEWED","label":"GST & TDS schedules reviewed","done":false}]'::jsonb, 23800.00, 23800.00, 2)
ON CONFLICT DO NOTHING;

-- Sample Operational Data (Staff, Vendors, Visitors, Complaints, Notices, Governance, Support Tickets)
INSERT INTO staff_member (id, society_id, employee_code, full_name, phone, role, department, shift_name, assigned_gate, vendor_name) VALUES
    ('dddddddd-dddd-4ddd-8ddd-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'EMP-SEC-01', 'Vikram Singh', '+919876543214', 'SECURITY_GUARD', 'SECURITY', 'MORNING', 'Main Gate', 'ShieldGuard Security Pvt Ltd'),
    ('dddddddd-dddd-4ddd-8ddd-000000000002'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'EMP-FAC-01', 'Rajesh Kumar', '+919876543215', 'FACILITY_MANAGER', 'FACILITY', 'DAY', NULL, 'In-house')
ON CONFLICT (society_id, employee_code) DO NOTHING;

INSERT INTO vendor (id, society_id, name, company_name, category, contact_person, phone, email, gstin) VALUES
    ('eeeeeeee-eeee-4eee-8eee-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'Schindler Elevator Care', 'Schindler India Pvt Ltd', 'ELEVATOR', 'Arjun Rao', '+919820011223', 'amc@schindler.example', '27AAACS1234F1Z5'),
    ('eeeeeeee-eeee-4eee-8eee-000000000002'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'AquaPure WTP Services', 'AquaPure Enviro Ltd', 'WATER_PLUMBING', 'Kiran Joshi', '+919820044556', 'ops@aquapure.example', '27AABCA5678H1Z9')
ON CONFLICT DO NOTHING;

INSERT INTO asset (society_id, asset_code, name, category, location, wing, manufacturer, model_number, health_score, status, next_service_date) VALUES
    ('11111111-1111-4111-8111-000000000001'::uuid, 'AST-LIFT-A1', 'Tower A Passenger Elevator 1', 'ELEVATOR', 'Tower A Lobby', 'A', 'Schindler', '3300 XL', 95, 'OPERATIONAL', CURRENT_DATE + 12),
    ('11111111-1111-4111-8111-000000000001'::uuid, 'AST-DG-01', '250kVA Diesel Generator', 'POWER_BACKUP', 'Utility Yard', NULL, 'Kirloskar', 'KG1-250WS', 88, 'OPERATIONAL', CURRENT_DATE + 5)
ON CONFLICT (society_id, asset_code) DO NOTHING;

INSERT INTO visitor_pass (society_id, unit_id, unit_label, created_by_user_id, visitor_name, visitor_phone, visitor_type, company_name, purpose, vehicle_number, pass_code, qr_token, status) VALUES
    ('11111111-1111-4111-8111-000000000001'::uuid, '55555555-5555-4555-8555-000000000101'::uuid, 'A-101', '33333333-3333-4333-8333-000000000001'::uuid, 'Aarav Kulkarni', '+919811223344', 'GUEST', NULL, 'Family Dinner Visit', 'MH12TR9081', '482910', 'qr-pgh-482910', 'EXPECTED'),
    ('11111111-1111-4111-8111-000000000001'::uuid, '55555555-5555-4555-8555-000000000202'::uuid, 'B-202', '33333333-3333-4333-8333-000000000004'::uuid, 'BlueDart Courier', '+919822334455', 'DELIVERY', 'BlueDart', 'Package Delivery', NULL, '719204', 'qr-pgh-719204', 'EXPECTED')
ON CONFLICT (society_id, pass_code) DO NOTHING;

INSERT INTO complaint (society_id, ticket_number, unit_id, unit_label, wing, reported_by_user_id, reported_by_name, category, title, description, priority, status, assignee_name, assignee_role) VALUES
    ('11111111-1111-4111-8111-000000000001'::uuid, 'CMP-2026-101', '55555555-5555-4555-8555-000000000101'::uuid, 'A-101', 'A', '33333333-3333-4333-8333-000000000001'::uuid, 'Rohan Sharma', 'PLUMBING', 'Low water pressure in master bathroom', 'Morning pressure drops sharply between 7 AM and 9 AM.', 'HIGH', 'IN_PROGRESS', 'Rajesh Kumar', 'FACILITY_MANAGER'),
    ('11111111-1111-4111-8111-000000000001'::uuid, 'CMP-2026-102', '55555555-5555-4555-8555-000000000202'::uuid, 'B-202', 'B', '33333333-3333-4333-8333-000000000004'::uuid, 'Priya Mehta', 'ELECTRICAL', 'Basement B1 pillar LED flickering', 'Flickering near parking slot B1-14.', 'MEDIUM', 'OPEN', 'Rajesh Kumar', 'FACILITY_MANAGER')
ON CONFLICT (society_id, ticket_number) DO NOTHING;

INSERT INTO notice (society_id, title, content, category, priority, target, status, requires_acknowledgement, published_at, created_by_user_id, created_by_name, total_target_count) VALUES
    ('11111111-1111-4111-8111-000000000001'::uuid, 'Annual Fire Safety & Evacuation Mock Drill', 'Mandatory fire safety mock drill this Sunday at 10:00 AM near Central Lawn.', 'SAFETY', 'HIGH', 'ALL', 'PUBLISHED', TRUE, now() - interval '2 days', '33333333-3333-4333-8333-000000000008'::uuid, 'Suresh Patil', 120),
    ('11111111-1111-4111-8111-000000000001'::uuid, 'Overhead Tank Cleaning Schedule', 'Tower A and B overhead tanks will be cleaned on Wednesday 10 AM - 2 PM.', 'MAINTENANCE', 'NORMAL', 'ALL', 'PUBLISHED', FALSE, now() - interval '1 day', '33333333-3333-4333-8333-000000000006'::uuid, 'Rajesh Kumar', 120)
ON CONFLICT DO NOTHING;

INSERT INTO governance_meeting (id, society_id, title, meeting_type, description, venue, scheduled_start, scheduled_end, quorum_required, status, called_by) VALUES
    ('ffffffff-ffff-4fff-8fff-000000000001'::uuid, '11111111-1111-4111-8111-000000000001'::uuid, 'Q4 Managing Committee & Budget Review', 'MANAGING_COMMITTEE', 'Review solar rooftop AMC and EV charging tariff schedule.', 'Clubhouse Boardroom / Zoom', now() + interval '3 days', now() + interval '3 days 2 hours', 10, 'SCHEDULED', 'Suresh Patil')
ON CONFLICT DO NOTHING;

INSERT INTO governance_resolution (society_id, meeting_id, resolution_number, title, description, category, voting_type, status, starts_at, ends_at, created_by) VALUES
    ('11111111-1111-4111-8111-000000000001'::uuid, 'ffffffff-ffff-4fff-8fff-000000000001'::uuid, 'RES-2026-09', 'Approve Common Area Solar Microgrid Upgrade', 'Approve INR 14.5L capital reserve utilization for 65kWp rooftop solar.', 'CAPEX', 'TWO_THIRDS_MAJORITY', 'OPEN', now() - interval '1 day', now() + interval '7 days', 'Suresh Patil')
ON CONFLICT (society_id, resolution_number) DO NOTHING;

INSERT INTO poll (society_id, title, description, category, options_json, ends_at, created_by) VALUES
    ('11111111-1111-4111-8111-000000000001'::uuid, 'Preferred Timing for Weekend Zumba & Yoga', 'Help us lock the trainer schedule for December.', 'AMENITIES', '[{"id":"opt-1","label":"7:00 AM - 8:00 AM","votes":28},{"id":"opt-2","label":"8:30 AM - 9:30 AM","votes":19},{"id":"opt-3","label":"5:30 PM - 6:30 PM","votes":24}]'::jsonb, now() + interval '5 days', 'Suresh Patil')
ON CONFLICT DO NOTHING;

INSERT INTO compliance_task (society_id, title, category, authority, frequency, due_date, status, assigned_to, penalty_risk) VALUES
    ('11111111-1111-4111-8111-000000000001'::uuid, 'Annual Statutory CHS Audit Report Filing', 'STATUTORY', 'Registrar of Co-operative Societies', 'ANNUAL', CURRENT_DATE + 18, 'DUE_SOON', 'Meera Iyer', 'Statutory penalty INR 5,000 + audit remark'),
    ('11111111-1111-4111-8111-000000000001'::uuid, 'Fire NOC Half-Yearly Form B Renewal', 'FIRE_SAFETY', 'PMRDA Fire Department', 'HALF_YEARLY', CURRENT_DATE + 9, 'DUE_SOON', 'Rajesh Kumar', 'Fire compliance notice risk')
ON CONFLICT DO NOTHING;

INSERT INTO platform_support_ticket (ticket_number, society_id, society_name, reporter_name, subject, category, priority, status, assigned_to, escalation_level) VALUES
    ('SUP-2026-401', '11111111-1111-4111-8111-000000000001'::uuid, 'Palm Grove Heights', 'Suresh Patil', 'Configure secondary Hikvision ANPR exit lane camera', 'HARDWARE_INTEGRATION', 'HIGH', 'OPEN', 'Platform Hardware Ops', 0)
ON CONFLICT (ticket_number) DO NOTHING;

INSERT INTO platform_dr_backup (backup_label, backup_type, checksum_sha256, verification_status, restore_tested_at, created_by) VALUES
    ('prod-daily-2026-11-27T0200Z', 'FULL_SNAPSHOT', 'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855', 'VERIFIED', now() - interval '6 hours', 'System Backup Scheduler')
ON CONFLICT DO NOTHING;
