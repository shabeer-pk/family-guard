import 'package:cloud_firestore/cloud_firestore.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:intl/intl.dart';

/// Firestore paths shared with the child app. familyId = parent's uid.
class Db {
  static final _fs = FirebaseFirestore.instance;

  static String get familyId => FirebaseAuth.instance.currentUser!.uid;

  static CollectionReference<Map<String, dynamic>> devices() =>
      _fs.collection('families').doc(familyId).collection('devices');

  static DocumentReference<Map<String, dynamic>> device(String id) => devices().doc(id);

  static DocumentReference<Map<String, dynamic>> policy(String id) =>
      device(id).collection('meta').doc('policy');

  static DocumentReference<Map<String, dynamic>> installedApps(String id) =>
      device(id).collection('meta').doc('apps');

  static DocumentReference<Map<String, dynamic>> usage(String id, DateTime day) =>
      device(id).collection('usage').doc(dayKey(day));

  static String dayKey(DateTime d) => DateFormat('yyyy-MM-dd').format(d);

  // ---- Policy edits (merge writes, so package names with dots are safe) ----

  static Future<void> setLimit(String id, String pkg, int? minutes) =>
      policy(id).set({
        'limits': {pkg: minutes ?? FieldValue.delete()}
      }, SetOptions(merge: true));

  static Future<void> setBlocked(String id, String pkg, bool blocked) =>
      policy(id).set({
        'blocked': blocked ? FieldValue.arrayUnion([pkg]) : FieldValue.arrayRemove([pkg])
      }, SetOptions(merge: true));

  static Future<void> setPaused(String id, bool paused) =>
      policy(id).set({'paused': paused}, SetOptions(merge: true));

  static Future<void> setBedtime(String id, bool enabled, String start, String end) =>
      policy(id).set({
        'bedtime': {'enabled': enabled, 'start': start, 'end': end}
      }, SetOptions(merge: true));

  static Future<void> releaseDevice(String id) =>
      policy(id).set({'releaseDeviceOwner': true}, SetOptions(merge: true));
}

String formatMinutes(num m) {
  final h = m ~/ 60, min = m % 60;
  if (h == 0) return '${min}m';
  return '${h}h ${min}m';
}
