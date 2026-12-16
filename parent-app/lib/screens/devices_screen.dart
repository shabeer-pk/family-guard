import 'package:firebase_auth/firebase_auth.dart';
import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../data.dart';
import 'device_screen.dart';

/// All children's phones linked to this parent account.
class DevicesScreen extends StatelessWidget {
  const DevicesScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('കുട്ടികളുടെ ഫോണുകൾ'),
        actions: [
          IconButton(
            tooltip: 'Sign out',
            icon: const Icon(Icons.logout),
            onPressed: () => FirebaseAuth.instance.signOut(),
          ),
        ],
      ),
      body: StreamBuilder(
        stream: Db.devices().snapshots(),
        builder: (context, snap) {
          if (!snap.hasData) return const Center(child: CircularProgressIndicator());
          final docs = snap.data!.docs;
          if (docs.isEmpty) {
            return const Padding(
              padding: EdgeInsets.all(24),
              child: Text(
                'ഇതുവരെ ഫോണുകളൊന്നും ചേർത്തിട്ടില്ല.\n\n'
                'കുട്ടിയുടെ ഫോണിൽ Family Guard Child app install ചെയ്ത്, '
                'ഇതേ email/password ഉപയോഗിച്ച് sign in ചെയ്യുക.',
              ),
            );
          }
          return ListView(
            children: [
              for (final d in docs) _DeviceTile(id: d.id, data: d.data()),
            ],
          );
        },
      ),
    );
  }
}

class _DeviceTile extends StatelessWidget {
  const _DeviceTile({required this.id, required this.data});
  final String id;
  final Map<String, dynamic> data;

  @override
  Widget build(BuildContext context) {
    final lastSeen = (data['lastSeen'] as dynamic)?.toDate() as DateTime?;
    final online = lastSeen != null && DateTime.now().difference(lastSeen).inMinutes < 15;
    final problems = <String>[
      if (data['usageAccess'] != true) 'Usage Access ഓഫ് ആണ്',
      if (data['deviceOwner'] != true) 'Device Owner അല്ല (block നടക്കില്ല)',
    ];
    return Card(
      margin: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
      child: ListTile(
        leading: Icon(Icons.phone_android, color: online ? Colors.teal : Colors.grey),
        title: Text(data['name'] ?? 'Phone'),
        subtitle: Text([
          lastSeen == null
              ? 'ഇതുവരെ data വന്നിട്ടില്ല'
              : 'Last seen ${DateFormat('d MMM, h:mm a').format(lastSeen)}',
          ...problems.map((p) => '⚠️ $p'),
        ].join('\n')),
        isThreeLine: problems.isNotEmpty,
        trailing: const Icon(Icons.chevron_right),
        onTap: () => Navigator.push(
          context,
          MaterialPageRoute(builder: (_) => DeviceScreen(deviceId: id, name: data['name'] ?? 'Phone')),
        ),
      ),
    );
  }
}
