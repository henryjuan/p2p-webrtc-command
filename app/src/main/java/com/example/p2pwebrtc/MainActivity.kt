package com.example.p2pwebrtc

import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.p2pwebrtc.databinding.ActivityMainBinding
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private val logAdapter = CommandLogAdapter()
    private val commandButtons = mutableListOf<MaterialButton>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.recyclerCommandLog.layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        binding.recyclerCommandLog.adapter = logAdapter

        binding.buttonCreateOffer.setOnClickListener {
            viewModel.createOffer()
        }
        binding.buttonApplyRemote.setOnClickListener {
            val raw = binding.inputRemoteSdp.text?.toString()?.trim().orEmpty()
            if (raw.isNotEmpty()) {
                viewModel.applyRemoteSignal(raw)
            }
        }

        inflateCommandButtons()
        observeState()
        observeEvents()
    }

    override fun onDestroy() {
        binding.recyclerCommandLog.adapter = null
        commandButtons.clear()
        super.onDestroy()
    }

    private fun inflateCommandButtons() {
        binding.containerCommands.removeAllViews()
        RemoteCommands.presets.forEach { command ->
            val button = MaterialButton(this).apply {
                text = command.label
                contentDescription = command.description
                isEnabled = false
                setOnClickListener {
                    viewModel.sendCommand(command)
                }
            }
            binding.containerCommands.addView(button)
            commandButtons += button
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.textConnectionStatus.text = getString(R.string.connection_state_placeholder, state.connectionState)
                    binding.textIceStatus.text = getString(R.string.ice_status_placeholder, state.iceState, state.dataChannelState)
                    binding.textLocalSdp.text = state.localSignal
                    commandButtons.forEach { it.isEnabled = state.canSendCommands }
                    logAdapter.submitList(state.commandLog) {
                        if (state.commandLog.isNotEmpty()) {
                            binding.recyclerCommandLog.scrollToPosition(state.commandLog.lastIndex)
                        }
                    }
                }
            }
        }
    }

    private fun observeEvents() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collect { message ->
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
