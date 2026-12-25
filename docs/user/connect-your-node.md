# Connect your node

The gateway is the node that you carry. It receives the positions of the collars and gives them to the phone. The app asks for it when you choose **Use my collars**. You can leave it for later, and come back in **Gateways**.

## Over Bluetooth

1. Turn on your node and keep it close. Close any other app that uses it: a node with a connection does not show itself.
2. Touch **Search by Bluetooth**. Android asks for the permission of nearby devices.
3. Touch **Connect** on your node. Android asks for its PIN. It is on its screen. If it has no screen and it is new, it is usually 123456.

## Over Wi-Fi

If your node is in the same Wi-Fi network as the phone, touch **Add a node by its Wi-Fi address** and write the address that the node shows. On Android 17, the phone asks for the permission of the local network.

## Next time

The app connects by itself to the node that says **Connects automatically**. To use another one from now on, touch **Connect automatically** on it. If the connection is lost, it tries again until the node comes back.

## The PIN of your node

Everybody knows the PIN of a new node, so whoever comes near could connect to it. When you set up a node in **More**, **Set up a node**, the app gives it a PIN of its own. The app remembers it, and gives it to Android when it asks.

To connect with another phone, touch **Show the PIN** in **Gateways**. Your phone asks for its lock first.

## What the app may say

| Message | What to do |
| --- | --- |
| The node has no region | Its radio does not send or receive until it has one. Choose it in **More**, **Set up a node** |
| The node has no channel | Create [your private channel](set-up-a-collar.md) and write it in the node |
| Whoever comes near can connect to this node | It has the PIN of the factory, or none. Set it up with the app |
| The PIN is not right | Write the one of its screen. If somebody has reset the node, it is 123456 again |
| The firmware is too old | [Update the firmware](https://meshtastic.org/docs/getting-started/flashing-firmware/) of the node |
| The firmware is newer than the last one tested | You can use the node. If something fails, look for an update of the app |

The versions that we have tried are in [Compatibility](../COMPATIBILITY.md).
